package policytorules.eval;

import policytorules.model.Constraint;
import policytorules.model.Template;

import java.util.Collection;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Text-level scoring: compares extracted rules with the gold rules exactly, and names the kind of
 * mistake behind every extra rule.
 */
public final class Matcher {

    /** Why an extracted rule is not in the gold set. */
    public enum ErrorKind {
        /** Right template and activities, wrong number (e.g. 1000 instead of 10000). */
        WRONG_VALUE,
        /** Same two activities, A and B swapped (e.g. PRECEDENCE(b, a)). */
        REVERSED,
        /** Same activities, different template (e.g. RESPONSE where the text means PRECEDENCE). */
        WRONG_TEMPLATE,
        /** Shares an activity with a gold rule but is otherwise different. */
        PARTIAL,
        /** Has nothing to do with any gold rule: an invented rule. */
        UNSUPPORTED
    }

    public record Score(int tp, int fp, int fn, Map<ErrorKind, Integer> errors) {
        public double precision() { return tp + fp == 0 ? 1.0 : (double) tp / (tp + fp); }
        public double recall() { return tp + fn == 0 ? 1.0 : (double) tp / (tp + fn); }
    }

    private Matcher() {}

    public static Score score(Collection<Constraint> extracted, Collection<Constraint> gold) {
        Set<Constraint> g = new HashSet<>(gold);
        int tp = 0, fp = 0;
        Map<ErrorKind, Integer> errors = new EnumMap<>(ErrorKind.class);
        for (Constraint c : new HashSet<>(extracted)) {
            if (g.contains(c)) tp++;
            else {
                fp++;
                errors.merge(classify(c, gold), 1, Integer::sum);
            }
        }
        return new Score(tp, fp, g.size() - tp, errors);
    }

    static ErrorKind classify(Constraint c, Collection<Constraint> gold) {
        for (Constraint g : gold) {
            if (g.template() == c.template() && g.a().equals(c.a()) && java.util.Objects.equals(g.b(), c.b())) {
                return ErrorKind.WRONG_VALUE;
            }
        }
        for (Constraint g : gold) {
            if (g.b() != null && c.b() != null && g.a().equals(c.b()) && g.b().equals(c.a())
                    && sameFamily(g.template(), c.template())) {
                return ErrorKind.REVERSED;
            }
        }
        for (Constraint g : gold) {
            if (g.activities().equals(c.activities())) return ErrorKind.WRONG_TEMPLATE;
        }
        for (Constraint g : gold) {
            if (g.activities().stream().anyMatch(c.activities()::contains)) return ErrorKind.PARTIAL;
        }
        return ErrorKind.UNSUPPORTED;
    }

    /** RESPONSE(a,b) vs PRECEDENCE(b,a) is the classic "reversed" mix-up, so they count as one family. */
    private static boolean sameFamily(Template x, Template y) {
        Set<Template> ordering = Set.of(Template.RESPONSE, Template.PRECEDENCE, Template.PRECEDENCE_ABOVE);
        return x == y || (ordering.contains(x) && ordering.contains(y));
    }
}
