package policytorules.model;

import java.util.Map;

/** One step of a case: the activity and its numeric attributes (e.g. amount = 800). */
public record Event(String activity, Map<String, Double> attrs) {

    public Event {
        attrs = Map.copyOf(attrs);
    }

    public static Event of(String activity) {
        return new Event(activity, Map.of());
    }

    public static Event of(String activity, String attr, double value) {
        return new Event(activity, Map.of(attr, value));
    }

    @Override
    public String toString() {
        if (attrs.isEmpty()) return activity;
        StringBuilder s = new StringBuilder(activity).append('(');
        attrs.forEach((k, v) -> s.append(k).append('=').append(v.longValue()).append(' '));
        return s.deleteCharAt(s.length() - 1).append(')').toString();
    }
}
