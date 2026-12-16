package policytorules;

import org.junit.jupiter.api.Test;
import policytorules.data.Json;
import policytorules.eval.Behaviour;
import policytorules.eval.Matcher;
import policytorules.eval.TraceGen;
import policytorules.extract.Condition;
import policytorules.extract.Extractor;
import policytorules.extract.Prompts;
import policytorules.llm.Llm;
import policytorules.model.Constraint;
import policytorules.model.Policy;
import policytorules.model.Template;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class ExtractorTest {

    static Policy p01() throws Exception {
        return DatasetTest.data().policies().get(0);
    }

    @Test
    void parses_a_good_answer_and_is_lenient_about_spelling_and_numbers() throws Exception {
        String raw = """
                {"constraints": [
                  {"template": "init", "a": "Create_Requisition"},
                  {"template": "precedence-above", "a": "director_signoff", "b": "place_order", "attr": "amount", "value": "10,000 euros"},
                  {"template": "PRECEDENCE", "a": "record_goods_receipt", "b": "pay_invoice"},
                  {"template": "AT_MOST_ONE", "a": "pay_invoice", "b": "ignored", "value": 3}
                ]}""";
        Extractor.Result r = Extractor.parse(p01(), Condition.FEW_SHOT, raw, 0);
        assertTrue(r.parsed());
        assertEquals(Set.copyOf(p01().gold()), r.rules());
        assertEquals(0, r.invalid());
    }

    @Test
    void drops_and_counts_rules_with_unknown_names() throws Exception {
        String raw = """
                {"constraints": [
                  {"template": "EVENTUALLY", "a": "pay_invoice"},
                  {"template": "INIT", "a": "send_invoice"},
                  {"template": "MAX_VALUE", "a": "pay_invoice", "attr": "amount", "value": 5},
                  {"template": "MAX_VALUE", "a": "place_order", "attr": "amount", "value": "lots"},
                  {"template": "PRECEDENCE", "a": "place_order", "b": "place_order"},
                  {"template": "PRECEDENCE", "a": "place_order", "b": "pay_invoice"}
                ]}""";
        Extractor.Result r = Extractor.parse(p01(), Condition.ZERO_SHOT, raw, 0);
        assertEquals(5, r.invalid(), "unknown template, unknown activity, attribute on the wrong activity, no number, a==b");
        assertEquals(Set.of(Constraint.of(Template.PRECEDENCE, "place_order", "pay_invoice")), r.rules());
    }

    @Test
    void not_json_counts_as_unparsed() throws Exception {
        Extractor.Result r = Extractor.parse(p01(), Condition.ZERO_SHOT, "Sure! Here are the rules: ...", 0);
        assertFalse(r.parsed());
        assertTrue(r.rules().isEmpty());
    }

    @Test
    void quoted_condition_drops_rules_whose_quote_is_not_in_the_text() throws Exception {
        String raw = """
                {"constraints": [
                  {"template": "INIT", "a": "create_requisition", "quote": "Every purchase begins with a purchase requisition"},
                  {"template": "AT_MOST_ONE", "a": "pay_invoice", "quote": "Invoices may only be paid one time."},
                  {"template": "PRECEDENCE", "a": "record_goods_receipt", "b": "pay_invoice"}
                ]}""";
        Extractor.Result r = Extractor.parse(p01(), Condition.FEW_SHOT_QUOTED, raw, 0);
        assertEquals(Set.of(Constraint.of(Template.INIT, "create_requisition")), r.rules());
        assertEquals(2, r.ungrounded(), "a paraphrased quote and a missing quote");
        assertEquals(2, r.ungroundedCorrect(), "both dropped rules were actually right: the filter's cost");

        // Without quotes required, the same answer keeps all three.
        assertEquals(3, Extractor.parse(p01(), Condition.FEW_SHOT, raw, 0).rules().size());
    }

    @Test
    void the_few_shot_answers_parse_back_to_exactly_their_gold_rules() throws Exception {
        // Guards the prompt: the worked examples must be in the very format the parser accepts.
        for (Policy ex : DatasetTest.data().examples()) {
            for (Condition c : Condition.values()) {
                String answer = PromptsAccess.answer(ex, c.quotes);
                Extractor.Result r = Extractor.parse(ex, c, answer, 0);
                assertEquals(Set.copyOf(ex.gold()), r.rules(), ex.id() + " " + c);
            }
        }
    }

    @Test
    void prompts_include_examples_only_when_the_condition_says_so() throws Exception {
        List<Policy> ex = DatasetTest.data().examples();
        assertEquals(2, Prompts.build(p01(), Condition.ZERO_SHOT, ex).size());
        assertEquals(6, Prompts.build(p01(), Condition.FEW_SHOT, ex).size());
        String sys = Prompts.build(p01(), Condition.FEW_SHOT_QUOTED, ex).get(0).content();
        assertTrue(sys.contains("word for word"));
        String last = Prompts.build(p01(), Condition.ZERO_SHOT, ex).get(1).content();
        assertTrue(last.contains("place_order: the order is placed with the supplier (attributes: amount)"));
        assertTrue(last.contains(p01().text()));
    }

    @Test
    void full_pipeline_with_a_scripted_llm(@org.junit.jupiter.api.io.TempDir Path tmp) throws Exception {
        // A fake LLM that returns the gold answer for P01 and an empty list for everything else.
        Json.Dataset data = DatasetTest.data();
        Json.Dataset small = new Json.Dataset(data.examples(), data.policies().subList(0, 2));
        Llm fake = new Llm() {
            public String chat(List<Message> messages, int seed) throws Exception {
                String last = messages.get(messages.size() - 1).content();
                return last.contains("purchase requisition")
                        ? PromptsAccess.answer(small.policies().get(0), false)
                        : "{\"constraints\": []}";
            }
            public String name() { return "fake"; }
        };
        new Experiment().run(small, fake, 1, tmp);
        List<String> csv = Files.readAllLines(tmp.resolve("results.csv"));
        assertEquals(1 + 2 * Condition.values().length, csv.size());
        assertTrue(csv.get(1).startsWith("P01,\"purchase orders\",ZERO_SHOT,1,true,4,4,0,0,"), csv.get(1));
        assertTrue(Files.readString(tmp.resolve("summary.md")).contains("| ZERO_SHOT |"));
    }

    @Test
    void perfect_rules_give_perfect_behaviour_and_no_rules_miss_every_violation() throws Exception {
        Policy p = p01();
        List<TraceGen.Labelled> cases = TraceGen.generate(p, 400, 42);
        Behaviour.Score perfect = Behaviour.score(p.gold(), cases);
        assertEquals(0, perfect.falseAlarms());
        assertEquals(0, perfect.missedViolations());
        Behaviour.Score none = Behaviour.score(List.of(), cases);
        assertEquals(none.violatingCases(), none.missedViolations());
        assertEquals(0, none.falseAlarms());
    }

    @Test
    void matcher_names_the_mistake() {
        List<Constraint> gold = List.of(
                Constraint.of(Template.PRECEDENCE, "check", "pay"),
                Constraint.maxValue("pay", "amount", 1000),
                Constraint.of(Template.NOT_COEXISTENCE, "pay", "reject"));
        Matcher.Score s = Matcher.score(List.of(
                Constraint.of(Template.PRECEDENCE, "check", "pay"),      // right
                Constraint.maxValue("pay", "amount", 100),              // wrong value
                Constraint.of(Template.RESPONSE, "pay", "check"),       // reversed
                Constraint.of(Template.RESPONSE, "check", "pay"),       // wrong template
                Constraint.of(Template.AT_MOST_ONE, "reject"),          // partial
                Constraint.of(Template.INIT, "start")), gold);          // unsupported
        assertEquals(1, s.tp());
        assertEquals(5, s.fp());
        assertEquals(2, s.fn());
        for (Matcher.ErrorKind k : Matcher.ErrorKind.values()) assertEquals(1, s.errors().get(k), k.name());
    }

    /** Prompts.answer is package-private; this tiny bridge keeps it that way for normal code. */
    static final class PromptsAccess {
        static String answer(Policy p, boolean quotes) throws Exception {
            var m = Prompts.class.getDeclaredMethod("answer", Policy.class, boolean.class);
            m.setAccessible(true);
            return (String) m.invoke(null, p, quotes);
        }
    }
}
