package policytorules.eval;

import policytorules.check.Checker;
import policytorules.model.Constraint;
import policytorules.model.Event;
import policytorules.model.Policy;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;

/**
 * Builds the test cases for behaviour scoring. It starts from the valid cases written for each policy
 * and applies 1 to 3 small edits (delete, insert, swap neighbours, duplicate, change a number).
 * Such near-miss cases sit right at the edge of the rules, which is where a wrong rule shows.
 * Each case is then labelled by the gold rules. Fixed seed, so every run gets the same cases.
 */
public final class TraceGen {

    /** A test case and whether the gold rules accept it. */
    public record Labelled(List<Event> trace, boolean goldAccepts) {}

    private TraceGen() {}

    public static List<Labelled> generate(Policy policy, int attempts, long seed) {
        Random rnd = new Random(seed);
        Map<String, double[]> values = interestingValues(policy);
        Set<List<Event>> seen = new LinkedHashSet<>(policy.valid());
        for (int i = 0; i < attempts; i++) {
            List<Event> t = new ArrayList<>(policy.valid().get(rnd.nextInt(policy.valid().size())));
            int edits = 1 + rnd.nextInt(3);
            for (int e = 0; e < edits; e++) mutate(t, policy, values, rnd);
            if (t.size() <= 12) seen.add(List.copyOf(t));
        }
        List<Labelled> out = new ArrayList<>();
        for (List<Event> t : seen) out.add(new Labelled(t, Checker.conforms(policy.gold(), t)));
        return out;
    }

    private static void mutate(List<Event> t, Policy p, Map<String, double[]> values, Random rnd) {
        int op = rnd.nextInt(5);
        switch (op) {
            case 0 -> { if (!t.isEmpty()) t.remove(rnd.nextInt(t.size())); }
            case 1 -> t.add(rnd.nextInt(t.size() + 1), randomEvent(p, values, rnd));
            case 2 -> {
                if (t.size() >= 2) {
                    int i = rnd.nextInt(t.size() - 1);
                    Event x = t.get(i);
                    t.set(i, t.get(i + 1));
                    t.set(i + 1, x);
                }
            }
            case 3 -> { if (!t.isEmpty()) { int i = rnd.nextInt(t.size()); t.add(i, t.get(i)); } }
            default -> {
                List<Integer> withAttrs = new ArrayList<>();
                for (int i = 0; i < t.size(); i++) if (!t.get(i).attrs().isEmpty()) withAttrs.add(i);
                if (withAttrs.isEmpty()) t.add(rnd.nextInt(t.size() + 1), randomEvent(p, values, rnd));
                else {
                    int i = withAttrs.get(rnd.nextInt(withAttrs.size()));
                    Event old = t.get(i);
                    t.set(i, withValues(old.activity(), p, values, rnd));
                }
            }
        }
    }

    private static Event randomEvent(Policy p, Map<String, double[]> values, Random rnd) {
        Policy.Activity a = p.activities().get(rnd.nextInt(p.activities().size()));
        return withValues(a.name(), p, values, rnd);
    }

    private static Event withValues(String activity, Policy p, Map<String, double[]> values, Random rnd) {
        Map<String, Double> attrs = new LinkedHashMap<>();
        for (String attr : p.activity(activity).orElseThrow().attrs()) {
            double[] options = values.get(attr);
            attrs.put(attr, options[rnd.nextInt(options.length)]);
        }
        return new Event(activity, attrs);
    }

    /**
     * Numbers worth trying for each attribute: every limit in the gold rules, just below and just above
     * it, double it, and the values used in the valid cases.
     */
    static Map<String, double[]> interestingValues(Policy p) {
        Map<String, TreeSet<Double>> found = new LinkedHashMap<>();
        for (Policy.Activity a : p.activities()) for (String attr : a.attrs()) found.computeIfAbsent(attr, k -> new TreeSet<>());
        for (Constraint c : p.gold()) {
            if (c.value() != null) {
                TreeSet<Double> s = found.computeIfAbsent(c.attr(), k -> new TreeSet<>());
                s.add(c.value());
                s.add(c.value() - 1);
                s.add(c.value() + 1);
                s.add(c.value() * 2);
            }
        }
        for (List<Event> t : p.valid()) for (Event e : t) e.attrs().forEach((k, v) -> found.get(k).add(v));
        Map<String, double[]> out = new LinkedHashMap<>();
        found.forEach((k, v) -> {
            if (v.isEmpty()) v.add(1.0);
            out.put(k, v.stream().mapToDouble(Double::doubleValue).toArray());
        });
        return out;
    }
}
