package policytorules;

import org.junit.jupiter.api.Test;
import policytorules.check.Checker;
import policytorules.model.Constraint;
import policytorules.model.Event;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static policytorules.model.Template.*;

class CheckerTest {

    static List<Event> t(String... acts) {
        return java.util.Arrays.stream(acts).map(Event::of).toList();
    }

    @Test
    void init() {
        assertTrue(Checker.holds(Constraint.of(INIT, "a"), t("a", "b")));
        assertFalse(Checker.holds(Constraint.of(INIT, "a"), t("b", "a")));
        assertFalse(Checker.holds(Constraint.of(INIT, "a"), t()));
    }

    @Test
    void existence_and_at_most_one() {
        assertTrue(Checker.holds(Constraint.of(EXISTENCE, "a"), t("b", "a")));
        assertFalse(Checker.holds(Constraint.of(EXISTENCE, "a"), t("b")));
        assertTrue(Checker.holds(Constraint.of(AT_MOST_ONE, "a"), t("b")));
        assertTrue(Checker.holds(Constraint.of(AT_MOST_ONE, "a"), t("a", "b")));
        assertFalse(Checker.holds(Constraint.of(AT_MOST_ONE, "a"), t("a", "b", "a")));
    }

    @Test
    void response_needs_a_b_after_every_a() {
        Constraint r = Constraint.of(RESPONSE, "a", "b");
        assertTrue(Checker.holds(r, t("x")), "no a: nothing to answer");
        assertTrue(Checker.holds(r, t("a", "x", "b")));
        assertFalse(Checker.holds(r, t("b", "a")), "the b came before the a");
        assertFalse(Checker.holds(r, t("a", "b", "a")), "the second a is never answered");
        assertTrue(Checker.holds(r, t("a", "a", "b")), "one b answers both");
    }

    @Test
    void precedence_needs_an_a_before_every_b() {
        Constraint p = Constraint.of(PRECEDENCE, "a", "b");
        assertTrue(Checker.holds(p, t("x")));
        assertTrue(Checker.holds(p, t("a", "b", "b")));
        assertFalse(Checker.holds(p, t("b", "a")));
        assertTrue(Checker.holds(p, t("a")), "a alone is fine; precedence does not demand b");
    }

    @Test
    void not_coexistence() {
        Constraint n = Constraint.of(NOT_COEXISTENCE, "a", "b");
        assertTrue(Checker.holds(n, t("a", "a")));
        assertFalse(Checker.holds(n, t("b", "x", "a")));
    }

    @Test
    void max_value_checks_only_that_activity() {
        Constraint m = Constraint.maxValue("pay", "amount", 1000);
        assertTrue(Checker.holds(m, List.of(Event.of("pay", "amount", 1000))), "the limit itself is allowed");
        assertFalse(Checker.holds(m, List.of(Event.of("pay", "amount", 1001))));
        assertTrue(Checker.holds(m, List.of(Event.of("other", "amount", 5000))));
    }

    @Test
    void precedence_above_only_applies_above_the_threshold() {
        Constraint p = Constraint.precedenceAbove("approve", "pay", "amount", 5000);
        assertTrue(Checker.holds(p, List.of(Event.of("pay", "amount", 5000))), "exactly 5000 is not above 5000");
        assertFalse(Checker.holds(p, List.of(Event.of("pay", "amount", 5001))));
        assertTrue(Checker.holds(p, List.of(Event.of("approve"), Event.of("pay", "amount", 9000))));
        assertFalse(Checker.holds(p, List.of(Event.of("pay", "amount", 9000), Event.of("approve"))));
    }

    @Test
    void unused_fields_are_cleared_so_equal_rules_are_equal() {
        assertEquals(Constraint.of(INIT, "a"), new Constraint(INIT, "a", "junk", "x", 3.0));
        assertEquals("PRECEDENCE_ABOVE(approve, pay, amount, 5000)",
                Constraint.precedenceAbove("approve", "pay", "amount", 5000).toString());
    }
}
