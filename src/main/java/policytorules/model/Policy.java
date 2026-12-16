package policytorules.model;

import java.util.List;
import java.util.Optional;

/**
 * A written business policy, the activities its process uses, the rules a careful human reads from it
 * (the gold standard), the sentence each gold rule comes from (filled in only for few-shot examples)
 * and a few cases that follow every rule.
 */
public record Policy(String id, String domain, String text, List<Activity> activities,
                     List<Constraint> gold, List<String> goldQuotes, List<List<Event>> valid) {

    /** An activity name the LLM must use, a plain-language description, and its numeric attributes. */
    public record Activity(String name, String description, List<String> attrs) {}

    public Optional<Activity> activity(String name) {
        return activities.stream().filter(a -> a.name().equals(name)).findFirst();
    }
}
