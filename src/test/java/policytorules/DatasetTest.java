package policytorules;

import org.junit.jupiter.api.Test;
import policytorules.check.Checker;
import policytorules.data.Json;
import policytorules.eval.TraceGen;
import policytorules.model.Constraint;
import policytorules.model.Event;
import policytorules.model.Policy;
import policytorules.model.Template;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** The hand-written dataset is the ground truth, so it gets checked like code. */
class DatasetTest {

    static Json.Dataset data() throws Exception {
        return Json.load(Path.of("data", "policies.json"));
    }

    static List<Policy> all() throws Exception {
        List<Policy> all = new ArrayList<>(data().examples());
        all.addAll(data().policies());
        return all;
    }

    @Test
    void sizes() throws Exception {
        assertEquals(2, data().examples().size());
        assertEquals(20, data().policies().size());
        assertEquals(97, data().policies().stream().mapToInt(p -> p.gold().size()).sum());
    }

    @Test
    void ids_are_unique_and_no_policy_repeats_a_gold_rule() throws Exception {
        Set<String> ids = new HashSet<>();
        for (Policy p : all()) {
            assertTrue(ids.add(p.id()), p.id());
            assertEquals(p.gold().size(), new HashSet<>(p.gold()).size(), p.id() + " has a duplicate gold rule");
        }
    }

    @Test
    void gold_rules_only_use_declared_activities_and_attributes() throws Exception {
        for (Policy p : all()) {
            for (Constraint c : p.gold()) {
                for (String a : c.activities()) assertTrue(p.activity(a).isPresent(), p.id() + ": " + c);
                if (c.template() == Template.MAX_VALUE) {
                    assertTrue(p.activity(c.a()).orElseThrow().attrs().contains(c.attr()), p.id() + ": " + c);
                }
                if (c.template() == Template.PRECEDENCE_ABOVE) {
                    assertTrue(p.activity(c.b()).orElseThrow().attrs().contains(c.attr()), p.id() + ": " + c);
                }
            }
        }
    }

    @Test
    void every_valid_case_follows_every_gold_rule() throws Exception {
        for (Policy p : all()) {
            for (List<Event> t : p.valid()) {
                assertEquals(List.of(), Checker.violated(p.gold(), t), p.id() + " valid case " + t);
                for (Event e : t) assertTrue(p.activity(e.activity()).isPresent(), p.id() + ": " + e);
            }
        }
    }

    @Test
    void examples_have_a_quote_for_every_gold_rule_and_it_is_in_the_text() throws Exception {
        for (Policy ex : data().examples()) {
            for (String q : ex.goldQuotes()) {
                assertNotNull(q, ex.id());
                assertTrue(ex.text().contains(q), ex.id() + ": " + q);
            }
        }
    }

    @Test
    void the_generated_cases_can_catch_every_single_gold_rule() throws Exception {
        // If no test case breaks a gold rule, forgetting that rule could never be noticed by behaviour scoring.
        for (Policy p : data().policies()) {
            List<TraceGen.Labelled> cases = TraceGen.generate(p, Experiment.TRACE_ATTEMPTS, Experiment.TRACE_SEED);
            assertTrue(cases.stream().anyMatch(TraceGen.Labelled::goldAccepts), p.id());
            assertTrue(cases.stream().anyMatch(c -> !c.goldAccepts()), p.id());
            for (Constraint g : p.gold()) {
                boolean caught = cases.stream().anyMatch(c -> !Checker.holds(g, c.trace())
                        && Checker.violated(p.gold(), c.trace()).size() == 1);
                assertTrue(caught, p.id() + ": no case breaks only " + g);
            }
        }
    }

    @Test
    void case_generation_is_repeatable() throws Exception {
        Policy p = data().policies().get(0);
        assertEquals(TraceGen.generate(p, 200, 7), TraceGen.generate(p, 200, 7));
    }
}
