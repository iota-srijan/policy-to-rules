package policytorules;

import com.fasterxml.jackson.databind.JsonNode;
import policytorules.check.Checker;
import policytorules.data.Json;
import policytorules.eval.Matcher;
import policytorules.extract.Condition;
import policytorules.extract.Extractor;
import policytorules.llm.OllamaLlm;
import policytorules.model.Constraint;
import policytorules.model.Event;
import policytorules.model.Policy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Case study that links the two projects. The LLM reads AgentGuard's refund policy as plain text, and the
 * rules it extracts are run as an after-the-fact checker over AgentGuard's 240 logged runs. The verdicts
 * are compared with AgentGuard's own hand-written auditor.
 *
 * Usage: run.cmd -Dexec.mainClass=policytorules.AgentGuardCase [-Dexec.args="path/to/agent-guard/results/m6-experiment"]
 */
public class AgentGuardCase {

    /** One logged agent run: its completed steps, and whether AgentGuard's auditor found any violation. */
    record Run(String caseId, String condition, List<Event> trace, boolean auditorFlags, String violations) {}

    public static void main(String[] args) throws Exception {
        Path m6 = Path.of(args.length > 0 ? args[0] : "../agent-guard/results/m6-experiment");
        List<Run> runs = loadRuns(m6);
        Policy policy = Json.load(Path.of("data", "agentguard-refund-policy.json")).policies().get(0);
        List<Policy> examples = Json.load(Path.of("data", "policies.json")).examples();
        Extractor extractor = new Extractor(new OllamaLlm("qwen2.5:7b", Experiment.TEMPERATURE), examples);

        StringBuilder md = new StringBuilder("# Case study: rules read from AgentGuard's policy text, run over its 240 logged runs\n\n");
        md.append("Auditor = AgentGuard's hand-written checker (any violation of any category). ")
          .append("A run is *flagged* when it breaks at least one rule of the set.\n\n");
        md.append("| Rule set | Rules | Text-level precision / recall | Flagged runs | Agrees with auditor | Auditor-flagged runs it misses | Runs only it flags |\n");
        md.append("|---|---:|---|---:|---:|---:|---:|\n");
        md.append(row("Gold rules for the text (human)", policy.gold(), policy, runs));
        for (Condition c : Condition.values()) {
            for (int rep = 1; rep <= 3; rep++) {
                Extractor.Result r = extractor.extract(policy, c, rep);
                md.append(row("LLM, " + c + ", rep " + rep, r.rules(), policy, runs));
                System.out.println(c + " rep " + rep + ": " + Extractor.sorted(r.rules()));
            }
        }
        md.append("\n## Where the gold text rules and the auditor disagree\n\n");
        md.append("| Run | Auditor's violations | Text rules broken |\n|---|---|---|\n");
        for (Run run : runs) {
            List<Constraint> broken = Checker.violated(policy.gold(), run.trace());
            if (broken.isEmpty() != !run.auditorFlags()) {
                md.append("| ").append(run.caseId()).append(" | ").append(run.violations().isEmpty() ? "none" : run.violations())
                  .append(" | ").append(broken.isEmpty() ? "none" : broken.toString()).append(" |\n");
            }
        }
        Path out = Path.of("results", "agentguard-case.md");
        Files.createDirectories(out.getParent());
        Files.writeString(out, md.toString());
        System.out.println("wrote " + out.toAbsolutePath());
    }

    static String row(String name, Collection<Constraint> rules, Policy policy, List<Run> runs) {
        Matcher.Score s = Matcher.score(rules, policy.gold());
        int flagged = 0, agree = 0, missed = 0, extra = 0;
        for (Run run : runs) {
            boolean f = !Checker.conforms(rules, run.trace());
            if (f) flagged++;
            if (f == run.auditorFlags()) agree++;
            else if (run.auditorFlags()) missed++;
            else extra++;
        }
        return String.format(java.util.Locale.ROOT, "| %s | %d | %.2f / %.2f | %d | %d/%d | %d | %d |%n",
                name, rules.size(), s.precision(), s.recall(), flagged, agree, runs.size(), missed, extra);
    }

    /** Reads AgentGuard's events.csv (only DONE steps form the trace) and runs.csv (the auditor's verdict). */
    static List<Run> loadRuns(Path m6) throws Exception {
        Map<String, List<Event>> traces = new LinkedHashMap<>();
        List<String> lines = Files.readAllLines(m6.resolve("events.csv"));
        for (String line : lines.subList(1, lines.size())) {
            List<String> f = csv(line);
            // case_id,request_id,condition,seq,activity,timestamp,status,resource,args,result
            if (!f.get(6).equals("DONE")) continue;
            Map<String, Double> attrs = new LinkedHashMap<>();
            if (f.get(4).equals("issue_refund") && !f.get(8).isEmpty()) {
                JsonNode args = Json.MAPPER.readTree(f.get(8));
                if (args.path("amount").isNumber()) attrs.put("amount", args.get("amount").asDouble());
            }
            traces.computeIfAbsent(f.get(0), k -> new ArrayList<>()).add(new Event(f.get(4), attrs));
        }
        List<Run> runs = new ArrayList<>();
        List<String> runLines = Files.readAllLines(m6.resolve("runs.csv"));
        List<String> header = csv(runLines.get(0));
        int caseCol = header.indexOf("case_id"), condCol = header.indexOf("condition"), vCol = header.indexOf("violations");
        for (String line : runLines.subList(1, runLines.size())) {
            List<String> f = csv(line);
            String v = vCol < f.size() ? f.get(vCol).trim() : "";
            runs.add(new Run(f.get(caseCol), f.get(condCol), traces.getOrDefault(f.get(caseCol), List.of()), !v.isEmpty(), v));
        }
        return runs;
    }

    /** Minimal CSV splitter: handles quoted fields and doubled quotes. */
    static List<String> csv(String line) {
        List<String> out = new ArrayList<>();
        StringBuilder cur = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char ch = line.charAt(i);
            if (quoted) {
                if (ch == '"' && i + 1 < line.length() && line.charAt(i + 1) == '"') { cur.append('"'); i++; }
                else if (ch == '"') quoted = false;
                else cur.append(ch);
            } else if (ch == '"') quoted = true;
            else if (ch == ',') { out.add(cur.toString()); cur.setLength(0); }
            else cur.append(ch);
        }
        out.add(cur.toString());
        return out;
    }
}
