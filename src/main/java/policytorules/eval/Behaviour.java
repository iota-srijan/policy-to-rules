package policytorules.eval;

import policytorules.check.Checker;
import policytorules.model.Constraint;

import java.util.Collection;
import java.util.List;

/**
 * Behaviour-level scoring: use the extracted rules as a guard over the test cases and compare its
 * decisions with the gold rules' decisions.
 * <ul>
 *   <li><b>missed violation</b>: gold says the case breaks the policy, the extracted rules let it through
 *       (in AgentGuard terms: a bad refund gets paid);</li>
 *   <li><b>false alarm</b>: gold says the case is fine, the extracted rules block it
 *       (a valid refund is stopped).</li>
 * </ul>
 */
public final class Behaviour {

    public record Score(int validCases, int falseAlarms, int violatingCases, int missedViolations) {
        public double falseAlarmRate() { return validCases == 0 ? 0 : (double) falseAlarms / validCases; }
        public double missRate() { return violatingCases == 0 ? 0 : (double) missedViolations / violatingCases; }
    }

    private Behaviour() {}

    public static Score score(Collection<Constraint> extracted, List<TraceGen.Labelled> cases) {
        int valid = 0, falseAlarms = 0, violating = 0, missed = 0;
        for (TraceGen.Labelled c : cases) {
            boolean accepts = Checker.conforms(extracted, c.trace());
            if (c.goldAccepts()) {
                valid++;
                if (!accepts) falseAlarms++;
            } else {
                violating++;
                if (accepts) missed++;
            }
        }
        return new Score(valid, falseAlarms, violating, missed);
    }
}
