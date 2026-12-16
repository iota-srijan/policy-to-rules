package policytorules.extract;

import com.fasterxml.jackson.databind.JsonNode;
import policytorules.data.Json;
import policytorules.llm.Llm;
import policytorules.model.Constraint;
import policytorules.model.Policy;
import policytorules.model.Template;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * Asks the LLM for a policy's rules and turns the reply into checked Constraint objects.
 * Nothing the LLM says is trusted: unknown templates, activities or attributes are dropped and counted.
 */
public final class Extractor {

    /** What came back from one LLM call. */
    public record Result(boolean parsed, Set<Constraint> rules, int invalid, int ungrounded,
                         int ungroundedCorrect, String raw, long millis) {}

    private final Llm llm;
    private final List<Policy> examples;

    public Extractor(Llm llm, List<Policy> examples) {
        this.llm = llm;
        this.examples = examples;
    }

    public Result extract(Policy policy, Condition condition, int seed) throws Exception {
        long start = System.currentTimeMillis();
        String raw = llm.chat(Prompts.build(policy, condition, examples), seed);
        long millis = System.currentTimeMillis() - start;
        return parse(policy, condition, raw, millis);
    }

    /** Public and static so the parsing rules can be unit-tested without an LLM. */
    public static Result parse(Policy policy, Condition condition, String raw, long millis) {
        JsonNode root;
        try {
            root = Json.MAPPER.readTree(raw);
        } catch (Exception e) {
            return new Result(false, Set.of(), 0, 0, 0, raw, millis);
        }
        JsonNode list = root.isArray() ? root : root.path("constraints");
        if (!list.isArray()) return new Result(false, Set.of(), 0, 0, 0, raw, millis);

        Set<Constraint> rules = new LinkedHashSet<>();
        int invalid = 0, ungrounded = 0, ungroundedCorrect = 0;
        Set<Constraint> gold = Set.copyOf(policy.gold());
        for (JsonNode item : list) {
            Optional<Constraint> c = toConstraint(policy, item);
            if (c.isEmpty()) {
                invalid++;
                continue;
            }
            if (condition.quotes && !grounded(policy.text(), item.path("quote").asText(""))) {
                ungrounded++;
                if (gold.contains(c.get())) ungroundedCorrect++;
                continue;
            }
            rules.add(c.get());
        }
        return new Result(true, rules, invalid, ungrounded, ungroundedCorrect, raw, millis);
    }

    static Optional<Constraint> toConstraint(Policy policy, JsonNode item) {
        Optional<Template> t = Template.parse(item.path("template").asText(null));
        if (t.isEmpty()) return Optional.empty();
        String a = name(item, "a");
        if (a == null || policy.activity(a).isEmpty()) return Optional.empty();
        String b = null;
        if (t.get().usesB()) {
            b = name(item, "b");
            if (b == null || policy.activity(b).isEmpty() || b.equals(a)) return Optional.empty();
        }
        String attr = null;
        Double value = null;
        if (t.get().usesValue()) {
            attr = name(item, "attr");
            // the attribute belongs to the activity being limited: A for MAX_VALUE, B for PRECEDENCE_ABOVE
            String owner = t.get() == Template.MAX_VALUE ? a : b;
            if (attr == null || !policy.activity(owner).orElseThrow().attrs().contains(attr)) return Optional.empty();
            value = number(item.path("value"));
            if (value == null) return Optional.empty();
        }
        return Optional.of(new Constraint(t.get(), a, b, attr, value));
    }

    private static String name(JsonNode item, String field) {
        JsonNode n = item.path(field);
        if (n.isMissingNode() || n.isNull()) return null;
        String s = n.asText().trim().toLowerCase(Locale.ROOT);
        return s.isEmpty() ? null : s;
    }

    /** Accepts 10000, 10000.0, "10,000", "10,000 euros", "€10000". */
    static Double number(JsonNode n) {
        if (n.isNumber()) return n.asDouble();
        if (!n.isTextual()) return null;
        String digits = n.asText().replaceAll("[^0-9.]", "");
        if (digits.isEmpty() || digits.equals(".")) return null;
        try {
            return Double.parseDouble(digits);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** The quote counts if, ignoring case, punctuation and spacing, it appears in the policy text. */
    static boolean grounded(String policyText, String quote) {
        String q = normalise(quote);
        return q.length() >= 12 && normalise(policyText).contains(q);
    }

    private static String normalise(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", " ").trim();
    }

    /** Small helper for reports. */
    public static List<String> sorted(Set<Constraint> rules) {
        List<String> out = new ArrayList<>();
        rules.forEach(r -> out.add(r.toString()));
        out.sort(null);
        return out;
    }
}
