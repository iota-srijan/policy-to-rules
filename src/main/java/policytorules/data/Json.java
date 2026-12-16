package policytorules.data;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import policytorules.model.Constraint;
import policytorules.model.Event;
import policytorules.model.Policy;
import policytorules.model.Template;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Reads the policy dataset (data/policies.json). */
public final class Json {

    public static final ObjectMapper MAPPER = new ObjectMapper();

    private Json() {}

    public static Dataset load(Path file) throws IOException {
        try (InputStream in = Files.newInputStream(file)) {
            return read(MAPPER.readTree(in));
        }
    }

    public static Dataset read(JsonNode root) {
        return new Dataset(policies(root.path("examples")), policies(root.path("policies")));
    }

    /** examples = used inside few-shot prompts only; policies = the test set. */
    public record Dataset(List<Policy> examples, List<Policy> policies) {}

    private static List<Policy> policies(JsonNode array) {
        List<Policy> out = new ArrayList<>();
        for (JsonNode p : array) {
            List<Policy.Activity> acts = new ArrayList<>();
            for (JsonNode a : p.path("activities")) {
                List<String> attrs = new ArrayList<>();
                a.path("attrs").forEach(x -> attrs.add(x.asText()));
                acts.add(new Policy.Activity(a.path("name").asText(), a.path("description").asText(), attrs));
            }
            List<Constraint> gold = new ArrayList<>();
            List<String> quotes = new ArrayList<>();
            for (JsonNode c : p.path("gold")) {
                gold.add(goldConstraint(c));
                quotes.add(text(c, "quote"));
            }
            List<List<Event>> valid = new ArrayList<>();
            for (JsonNode t : p.path("valid")) valid.add(trace(t));
            out.add(new Policy(p.path("id").asText(), p.path("domain").asText(), p.path("text").asText(),
                    acts, gold, quotes, valid));
        }
        return out;
    }

    /** Gold constraints are written in a strict short form: {"t": "PRECEDENCE", "a": "x", "b": "y"}. */
    static Constraint goldConstraint(JsonNode c) {
        Template t = Template.parse(c.path("t").asText())
                .orElseThrow(() -> new IllegalArgumentException("unknown template in gold: " + c));
        return new Constraint(t, text(c, "a"), text(c, "b"), text(c, "attr"),
                c.hasNonNull("value") ? c.get("value").asDouble() : null);
    }

    /** A trace is a list like [{"a": "pay", "amount": 900}, {"a": "notify"}]. */
    public static List<Event> trace(JsonNode t) {
        List<Event> events = new ArrayList<>();
        for (JsonNode e : t) {
            Map<String, Double> attrs = new LinkedHashMap<>();
            Iterator<Map.Entry<String, JsonNode>> fields = e.fields();
            while (fields.hasNext()) {
                var f = fields.next();
                if (!f.getKey().equals("a")) attrs.put(f.getKey(), f.getValue().asDouble());
            }
            events.add(new Event(e.path("a").asText(), attrs));
        }
        return events;
    }

    private static String text(JsonNode n, String field) {
        return n.hasNonNull(field) ? n.get(field).asText() : null;
    }
}
