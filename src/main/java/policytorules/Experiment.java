package policytorules;

import com.fasterxml.jackson.databind.node.ObjectNode;
import policytorules.data.Json;
import policytorules.eval.Behaviour;
import policytorules.eval.Matcher;
import policytorules.eval.TraceGen;
import policytorules.extract.Condition;
import policytorules.extract.Extractor;
import policytorules.llm.Llm;
import policytorules.llm.OllamaLlm;
import policytorules.model.Constraint;
import policytorules.model.Policy;
import policytorules.model.Template;

import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The main experiment: every test policy x every condition x N repeats.
 * Usage: run.cmd [repeats] [model]      (defaults: 3, qwen2.5:7b)
 * Output: out/run-<epoch>/ with results.csv, gold_hits.csv, extractions.jsonl and summary.md.
 */
public class Experiment {

    public static final double TEMPERATURE = 0.5;
    public static final int TRACE_ATTEMPTS = 400;
    public static final long TRACE_SEED = 42;

    public static void main(String[] args) throws Exception {
        int repeats = args.length > 0 ? Integer.parseInt(args[0]) : 3;
        String model = args.length > 1 ? args[1] : "qwen2.5:7b";
        Json.Dataset data = Json.load(Path.of("data", "policies.json"));
        Llm llm = new OllamaLlm(model, TEMPERATURE);
        Path dir = Path.of("out", "run-" + System.currentTimeMillis() / 1000);
        Files.createDirectories(dir);
        new Experiment().run(data, llm, repeats, dir);
    }

    public void run(Json.Dataset data, Llm llm, int repeats, Path dir) throws Exception {
        Extractor extractor = new Extractor(llm, data.examples());
        Map<String, List<TraceGen.Labelled>> cases = new LinkedHashMap<>();
        for (Policy p : data.policies()) cases.put(p.id(), TraceGen.generate(p, TRACE_ATTEMPTS, TRACE_SEED));

        List<Row> rows = new ArrayList<>();
        try (PrintWriter results = writer(dir.resolve("results.csv"));
             PrintWriter hits = writer(dir.resolve("gold_hits.csv"));
             PrintWriter raw = writer(dir.resolve("extractions.jsonl"))) {
            results.println(Row.HEADER);
            hits.println("policy,condition,rep,template,rule,found");
            int total = data.policies().size() * Condition.values().length * repeats, done = 0;
            for (int rep = 1; rep <= repeats; rep++) {
                for (Policy p : data.policies()) {
                    for (Condition c : Condition.values()) {
                        Extractor.Result r;
                        try {
                            r = extractor.extract(p, c, rep);
                        } catch (Exception e) {
                            System.err.println("LLM call failed for " + p.id() + " " + c + ": " + e.getMessage());
                            r = new Extractor.Result(false, java.util.Set.of(), 0, 0, 0, "ERROR " + e.getMessage(), 0);
                        }
                        Row row = new Row(p, c, rep, r, Matcher.score(r.rules(), p.gold()),
                                Behaviour.score(r.rules(), cases.get(p.id())));
                        rows.add(row);
                        results.println(row.csv());
                        for (Constraint g : p.gold()) {
                            hits.printf("%s,%s,%d,%s,\"%s\",%b%n", p.id(), c, rep, g.template(), g, r.rules().contains(g));
                        }
                        raw.println(jsonLine(p, c, rep, r));
                        results.flush();
                        hits.flush();
                        raw.flush();
                        done++;
                        System.out.printf("[%d/%d] %s %-16s rep %d: %d rules, tp=%d fp=%d fn=%d, %.1fs%n", done, total,
                                p.id(), c, rep, r.rules().size(), row.match.tp(), row.match.fp(), row.match.fn(),
                                r.millis() / 1000.0);
                    }
                }
            }
        }
        Files.writeString(dir.resolve("summary.md"), summary(rows, data, cases, llm.name(), repeats));
        System.out.println("wrote " + dir.toAbsolutePath());
    }

    /** One LLM extraction and its scores. */
    record Row(Policy policy, Condition condition, int rep, Extractor.Result result,
               Matcher.Score match, Behaviour.Score behaviour) {
        static final String HEADER = "policy,domain,condition,rep,parsed,extracted,tp,fp,fn,invalid,ungrounded,"
                + "ungrounded_correct,err_wrong_value,err_reversed,err_wrong_template,err_partial,err_unsupported,"
                + "valid_cases,false_alarms,violating_cases,missed_violations,seconds";

        String csv() {
            Map<Matcher.ErrorKind, Integer> e = match.errors();
            return String.join(",", policy.id(), "\"" + policy.domain() + "\"", condition.name(),
                    String.valueOf(rep), String.valueOf(result.parsed()), String.valueOf(result.rules().size()),
                    String.valueOf(match.tp()), String.valueOf(match.fp()), String.valueOf(match.fn()),
                    String.valueOf(result.invalid()), String.valueOf(result.ungrounded()),
                    String.valueOf(result.ungroundedCorrect()),
                    err(e, Matcher.ErrorKind.WRONG_VALUE), err(e, Matcher.ErrorKind.REVERSED),
                    err(e, Matcher.ErrorKind.WRONG_TEMPLATE), err(e, Matcher.ErrorKind.PARTIAL),
                    err(e, Matcher.ErrorKind.UNSUPPORTED),
                    String.valueOf(behaviour.validCases()), String.valueOf(behaviour.falseAlarms()),
                    String.valueOf(behaviour.violatingCases()), String.valueOf(behaviour.missedViolations()),
                    String.format(java.util.Locale.ROOT, "%.1f", result.millis() / 1000.0));
        }

        private static String err(Map<Matcher.ErrorKind, Integer> e, Matcher.ErrorKind k) {
            return String.valueOf(e.getOrDefault(k, 0));
        }
    }

    private static String jsonLine(Policy p, Condition c, int rep, Extractor.Result r) {
        ObjectNode o = Json.MAPPER.createObjectNode();
        o.put("policy", p.id());
        o.put("condition", c.name());
        o.put("rep", rep);
        o.put("parsed", r.parsed());
        var rules = o.putArray("rules");
        Extractor.sorted(r.rules()).forEach(rules::add);
        o.put("raw", r.raw());
        return o.toString();
    }

    static String summary(List<Row> rows, Json.Dataset data, Map<String, List<TraceGen.Labelled>> cases,
                          String model, int repeats) {
        StringBuilder s = new StringBuilder("# PolicyToRules run\n\n");
        int goldRules = data.policies().stream().mapToInt(p -> p.gold().size()).sum();
        int valid = 0, violating = 0;
        for (List<TraceGen.Labelled> l : cases.values()) for (TraceGen.Labelled x : l) if (x.goldAccepts()) valid++; else violating++;
        s.append(String.format("Model `%s`, temperature %.1f, %d repeats. %d policies, %d gold rules. "
                        + "Behaviour test set: %d valid and %d violating cases.%n%n",
                model, TEMPERATURE, repeats, data.policies().size(), goldRules, valid, violating));
        s.append("| Condition | Parsed | Precision | Recall | F1 | Exact rule set | Missed violations | False alarms | Dropped (no quote) | of which correct |\n");
        s.append("|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|\n");
        for (Condition c : Condition.values()) {
            int n = 0, parsed = 0, tp = 0, fp = 0, fn = 0, exact = 0, vc = 0, fa = 0, xc = 0, miss = 0, ung = 0, ungOk = 0;
            for (Row r : rows) {
                if (r.condition != c) continue;
                n++;
                if (r.result.parsed()) parsed++;
                tp += r.match.tp(); fp += r.match.fp(); fn += r.match.fn();
                if (r.match.fp() == 0 && r.match.fn() == 0) exact++;
                vc += r.behaviour.validCases(); fa += r.behaviour.falseAlarms();
                xc += r.behaviour.violatingCases(); miss += r.behaviour.missedViolations();
                ung += r.result.ungrounded(); ungOk += r.result.ungroundedCorrect();
            }
            double p = tp + fp == 0 ? 0 : (double) tp / (tp + fp), rc = tp + fn == 0 ? 0 : (double) tp / (tp + fn);
            double f1 = p + rc == 0 ? 0 : 2 * p * rc / (p + rc);
            s.append(String.format(java.util.Locale.ROOT, "| %s | %d/%d | %.3f | %.3f | %.3f | %d/%d | %.1f%% | %.1f%% | %d | %d |%n",
                    c, parsed, n, p, rc, f1, exact, n, 100.0 * miss / Math.max(1, xc), 100.0 * fa / Math.max(1, vc), ung, ungOk));
        }
        s.append("\n## Recall by template\n\n| Template |");
        for (Condition c : Condition.values()) s.append(' ').append(c).append(" |");
        s.append("\n|---|");
        for (Condition ignored : Condition.values()) s.append("---:|");
        s.append('\n');
        for (Template t : Template.values()) {
            s.append("| ").append(t).append(" |");
            for (Condition c : Condition.values()) {
                int found = 0, all = 0;
                for (Row r : rows) {
                    if (r.condition != c) continue;
                    for (Constraint g : r.policy.gold()) {
                        if (g.template() != t) continue;
                        all++;
                        if (r.result.rules().contains(g)) found++;
                    }
                }
                s.append(all == 0 ? " - |" : String.format(java.util.Locale.ROOT, " %d/%d |", found, all));
            }
            s.append('\n');
        }
        s.append("\n## Extra rules by kind of mistake\n\n| Condition |");
        for (Matcher.ErrorKind k : Matcher.ErrorKind.values()) s.append(' ').append(k).append(" |");
        s.append("\n|---|");
        for (Matcher.ErrorKind ignored : Matcher.ErrorKind.values()) s.append("---:|");
        s.append('\n');
        for (Condition c : Condition.values()) {
            Map<Matcher.ErrorKind, Integer> sum = new EnumMap<>(Matcher.ErrorKind.class);
            for (Row r : rows) if (r.condition == c) r.match.errors().forEach((k, v) -> sum.merge(k, v, Integer::sum));
            s.append("| ").append(c).append(" |");
            for (Matcher.ErrorKind k : Matcher.ErrorKind.values()) s.append(' ').append(sum.getOrDefault(k, 0)).append(" |");
            s.append('\n');
        }
        return s.toString();
    }

    private static PrintWriter writer(Path p) throws Exception {
        return new PrintWriter(Files.newBufferedWriter(p, StandardCharsets.UTF_8));
    }
}
