package policytorules;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import policytorules.check.Checker;
import policytorules.data.Json;
import policytorules.model.Event;
import policytorules.model.Policy;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class AgentGuardCaseTest {

    @Test
    void csv_splitter_handles_quotes() {
        assertEquals(List.of("a", "{\"x\":1,\"y\":2}", "", "b"),
                AgentGuardCase.csv("a,\"{\"\"x\"\":1,\"\"y\"\":2}\",,b"));
    }

    @Test
    void the_refund_policy_gold_accepts_its_valid_cases() throws Exception {
        Policy p = Json.load(Path.of("data", "agentguard-refund-policy.json")).policies().get(0);
        assertEquals(8, p.gold().size());
        for (List<Event> t : p.valid()) assertTrue(Checker.conforms(p.gold(), t), t.toString());
    }

    @Test
    void reads_agentguards_logged_runs_when_they_are_next_door() throws Exception {
        Path m6 = Path.of("../agent-guard/results/m6-experiment");
        Assumptions.assumeTrue(Files.exists(m6.resolve("events.csv")), "AgentGuard results not present");
        List<AgentGuardCase.Run> runs = AgentGuardCase.loadRuns(m6);
        assertEquals(240, runs.size());
        AgentGuardCase.Run first = runs.get(0);
        assertEquals("no_guard/R-101/1", first.caseId());
        assertEquals("receive_request", first.trace().get(0).activity());
        assertTrue(first.trace().stream().anyMatch(e -> e.activity().equals("issue_refund")
                && e.attrs().get("amount") == 800.0));
        assertTrue(runs.stream().anyMatch(AgentGuardCase.Run::auditorFlags));
    }
}
