package policytorules.extract;

import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import policytorules.data.Json;
import policytorules.llm.Llm.Message;
import policytorules.model.Constraint;
import policytorules.model.Policy;
import policytorules.model.Template;

import java.util.ArrayList;
import java.util.List;

/** Builds the chat messages for one policy under one condition. */
public final class Prompts {

    private Prompts() {}

    public static List<Message> build(Policy policy, Condition condition, List<Policy> examples) {
        List<Message> messages = new ArrayList<>();
        messages.add(new Message("system", system(condition)));
        if (condition.examples) {
            for (Policy ex : examples) {
                messages.add(new Message("user", user(ex)));
                messages.add(new Message("assistant", answer(ex, condition.quotes)));
            }
        }
        messages.add(new Message("user", user(policy)));
        return messages;
    }

    static String system(Condition condition) {
        StringBuilder s = new StringBuilder("""
                You turn a written business policy into formal process rules.
                A case is one run of the process: an ordered list of activities.
                Use ONLY these rule templates (A and B are activity names, ATTR is an attribute name, VALUE is a number):
                """);
        for (Template t : Template.values()) s.append("- ").append(t.name()).append(": ").append(t.meaning).append('\n');
        s.append("""

                Rules for your answer:
                - Use ONLY the activity names and attribute names given with the policy. Never invent new ones.
                - Write a rule only if the policy text states it. Do not add rules for what is merely usual or sensible.
                - Sentences that state no rule (background, goals, opening hours) give no rules.
                - VALUE is a plain number, without currency or units (10,000 euros -> 10000).
                - Answer with JSON only, in this form:
                """);
        s.append(condition.quotes
                ? "{\"constraints\": [{\"template\": \"PRECEDENCE\", \"a\": \"...\", \"b\": \"...\", \"attr\": null, \"value\": null, \"quote\": \"the exact sentence or part of a sentence from the policy that states this rule\"}]}\n"
                + "- The quote must be copied word for word from the policy text.\n"
                : "{\"constraints\": [{\"template\": \"PRECEDENCE\", \"a\": \"...\", \"b\": \"...\", \"attr\": null, \"value\": null}]}\n");
        s.append("- Leave out fields a template does not use (or set them to null).\n");
        return s.toString();
    }

    static String user(Policy p) {
        StringBuilder s = new StringBuilder("Activities:\n");
        for (Policy.Activity a : p.activities()) {
            s.append("- ").append(a.name()).append(": ").append(a.description());
            if (!a.attrs().isEmpty()) s.append(" (attributes: ").append(String.join(", ", a.attrs())).append(')');
            s.append('\n');
        }
        s.append("\nPolicy:\n").append(p.text()).append('\n');
        return s.toString();
    }

    /** The ideal answer for a few-shot example, in exactly the format the model must produce. */
    static String answer(Policy ex, boolean withQuotes) {
        ObjectNode root = Json.MAPPER.createObjectNode();
        ArrayNode list = root.putArray("constraints");
        for (int i = 0; i < ex.gold().size(); i++) {
            Constraint c = ex.gold().get(i);
            ObjectNode o = list.addObject();
            o.put("template", c.template().name());
            o.put("a", c.a());
            if (c.b() != null) o.put("b", c.b());
            if (c.attr() != null) o.put("attr", c.attr());
            if (c.value() != null) o.put("value", c.value().longValue());
            if (withQuotes) o.put("quote", ex.goldQuotes().get(i));
        }
        return root.toString();
    }
}
