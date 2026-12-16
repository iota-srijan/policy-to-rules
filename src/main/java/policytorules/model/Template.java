package policytorules.model;

import java.util.Locale;
import java.util.Optional;

/**
 * The constraint templates a policy can be turned into. Most come from the Declare language
 * (Pesic and van der Aalst); the last two add a numeric attribute, because business policies
 * are full of amounts and limits.
 */
public enum Template {
    /** The first event of every case is A. */
    INIT(Shape.ONE, "the first activity of every case is A"),
    /** A happens at least once in every case. */
    EXISTENCE(Shape.ONE, "A must happen at least once in every case"),
    /** A happens at most once in a case. */
    AT_MOST_ONE(Shape.ONE, "A happens at most once in a case"),
    /** Every A is followed, later, by a B. */
    RESPONSE(Shape.TWO, "every time A happens, B must happen at some point afterwards"),
    /** B may only happen if A happened before it. */
    PRECEDENCE(Shape.TWO, "B may only happen if A has happened before it"),
    /** A and B never both happen in the same case. */
    NOT_COEXISTENCE(Shape.TWO, "A and B never both happen in the same case"),
    /** Whenever A happens, its attribute ATTR is at most VALUE. */
    MAX_VALUE(Shape.ONE_VALUE, "whenever A happens, its attribute ATTR is at most VALUE"),
    /** B with ATTR above VALUE may only happen if A happened before it. */
    PRECEDENCE_ABOVE(Shape.TWO_VALUE, "B with attribute ATTR greater than VALUE may only happen if A has happened before it");

    /** Which fields a constraint of this template uses. */
    public enum Shape { ONE, TWO, ONE_VALUE, TWO_VALUE }

    public final Shape shape;
    public final String meaning;

    Template(Shape shape, String meaning) {
        this.shape = shape;
        this.meaning = meaning;
    }

    public boolean usesB() {
        return shape == Shape.TWO || shape == Shape.TWO_VALUE;
    }

    public boolean usesValue() {
        return shape == Shape.ONE_VALUE || shape == Shape.TWO_VALUE;
    }

    /** Lenient lookup: "Precedence", "precedence-above", "AT MOST ONE" all work. */
    public static Optional<Template> parse(String text) {
        if (text == null) return Optional.empty();
        String key = text.trim().toUpperCase(Locale.ROOT).replace('-', '_').replace(' ', '_');
        for (Template t : values()) if (t.name().equals(key)) return Optional.of(t);
        return Optional.empty();
    }
}
