package policytorules.model;

/**
 * One rule, e.g. PRECEDENCE(check_credit, approve_loan) or MAX_VALUE(refund, amount, 800).
 * Fields a template does not use are null. Two constraints are equal when every used field is equal,
 * so they can go in a Set and be compared with the gold standard directly.
 */
public record Constraint(Template template, String a, String b, String attr, Double value) {

    public Constraint {
        if (!template.usesB()) b = null;
        if (!template.usesValue()) {
            attr = null;
            value = null;
        }
    }

    public static Constraint of(Template t, String a) {
        return new Constraint(t, a, null, null, null);
    }

    public static Constraint of(Template t, String a, String b) {
        return new Constraint(t, a, b, null, null);
    }

    public static Constraint maxValue(String a, String attr, double value) {
        return new Constraint(Template.MAX_VALUE, a, null, attr, value);
    }

    public static Constraint precedenceAbove(String a, String b, String attr, double value) {
        return new Constraint(Template.PRECEDENCE_ABOVE, a, b, attr, value);
    }

    /** The activities this constraint talks about. */
    public java.util.Set<String> activities() {
        return b == null ? java.util.Set.of(a) : java.util.Set.of(a, b);
    }

    @Override
    public String toString() {
        String v = value == null ? "" : (value == Math.rint(value) ? String.valueOf(value.longValue()) : value.toString());
        return switch (template.shape) {
            case ONE -> template + "(" + a + ")";
            case TWO -> template + "(" + a + ", " + b + ")";
            case ONE_VALUE -> template + "(" + a + ", " + attr + ", " + v + ")";
            case TWO_VALUE -> template + "(" + a + ", " + b + ", " + attr + ", " + v + ")";
        };
    }
}
