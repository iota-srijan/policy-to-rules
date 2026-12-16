package policytorules.check;

import policytorules.model.Constraint;
import policytorules.model.Event;

import java.util.Collection;
import java.util.List;

/** Decides whether a case (a list of events in order) follows a rule. Pure functions, no state. */
public final class Checker {

    private Checker() {}

    public static boolean holds(Constraint c, List<Event> trace) {
        return switch (c.template()) {
            case INIT -> !trace.isEmpty() && trace.get(0).activity().equals(c.a());
            case EXISTENCE -> count(trace, c.a()) >= 1;
            case AT_MOST_ONE -> count(trace, c.a()) <= 1;
            case RESPONSE -> response(trace, c.a(), c.b());
            case PRECEDENCE -> precedence(trace, c.a(), c.b(), null, null);
            case NOT_COEXISTENCE -> count(trace, c.a()) == 0 || count(trace, c.b()) == 0;
            case MAX_VALUE -> trace.stream()
                    .filter(e -> e.activity().equals(c.a()))
                    .allMatch(e -> !e.attrs().containsKey(c.attr()) || e.attrs().get(c.attr()) <= c.value());
            case PRECEDENCE_ABOVE -> precedence(trace, c.a(), c.b(), c.attr(), c.value());
        };
    }

    /** True when the case follows every rule in the set. */
    public static boolean conforms(Collection<Constraint> rules, List<Event> trace) {
        for (Constraint c : rules) if (!holds(c, trace)) return false;
        return true;
    }

    public static List<Constraint> violated(Collection<Constraint> rules, List<Event> trace) {
        return rules.stream().filter(c -> !holds(c, trace)).toList();
    }

    private static long count(List<Event> trace, String activity) {
        return trace.stream().filter(e -> e.activity().equals(activity)).count();
    }

    private static boolean response(List<Event> trace, String a, String b) {
        boolean waiting = false;
        for (Event e : trace) {
            if (e.activity().equals(a)) waiting = true;
            else if (e.activity().equals(b)) waiting = false;
        }
        // Note: an event that is both a and b cannot exist (a != b in sensible rules); if a == b, the
        // first branch wins and the rule demands another a later, which is the Declare meaning.
        return !waiting;
    }

    /** Every b (only those with attr > threshold, if a threshold is given) needs an a before it. */
    private static boolean precedence(List<Event> trace, String a, String b, String attr, Double threshold) {
        boolean seenA = false;
        for (Event e : trace) {
            if (e.activity().equals(b) && !seenA) {
                if (threshold == null) return false;
                Double v = e.attrs().get(attr);
                if (v != null && v > threshold) return false;
            }
            if (e.activity().equals(a)) seenA = true;
        }
        return true;
    }
}
