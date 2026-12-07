package io.github.adityabsd.casetriage.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.adityabsd.casetriage.action.SimulatedActionAdapter;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.CaseStatus;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/**
 * Loads the real Spring wiring against MySQL (connection from MYSQL_URL / MYSQL_USER / MYSQL_PASSWORD).
 * Needs a running MySQL; GitHub Actions starts one.
 */
@SpringBootTest(properties = "triage.mode=baseline")
class ApplicationSmokeTest {

    @Autowired
    TriageController controller;

    @Autowired
    SimulatedActionAdapter adapter;

    @Test
    void caseIsSavedPausedApprovedAndAudited() {
        String id = "SMOKE-" + UUID.randomUUID().toString().substring(0, 8);
        CaseRecord started = controller.submit(new TriageController.NewCase(id, "Locked out",
                "My account is locked after too many failed login attempts. Email me at a.b@example.com"));
        assertEquals(CaseStatus.AWAITING_APPROVAL, started.status());

        CaseRecord reloaded = controller.get(id); // read back from MySQL
        assertEquals(started.proposedAction(), reloaded.proposedAction());

        CaseRecord done = controller.approve(id, new TriageController.Decision("aditya", null));
        assertEquals(CaseStatus.ACTION_EXECUTED, done.status());
        assertTrue(controller.audit(id).stream().map(AuditEntry::step).anyMatch("execute"::equals));
        assertTrue(controller.audit(id).stream().noneMatch(e -> (e.input() + e.output()).contains("a.b@example.com")));
    }

    @Test
    void tenSimultaneousApprovalsInMySqlRunTheActionOnce() throws Exception {
        String id = "RACE-" + UUID.randomUUID().toString().substring(0, 8);
        controller.submit(new TriageController.NewCase(id, "Sandbox access",
                "Please grant me access to the sandbox for testing."));
        int before = adapter.executions();

        int threads = 10;
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String approver = "approver-" + i;
            results.add(pool.submit(() -> {
                go.await();
                try {
                    controller.approve(id, new TriageController.Decision(approver, null));
                    return true;
                } catch (IllegalStateException refused) {
                    return false;
                }
            }));
        }
        go.countDown();
        int succeeded = 0;
        for (Future<Boolean> r : results) {
            succeeded += r.get(30, TimeUnit.SECONDS) ? 1 : 0;
        }
        pool.shutdownNow();

        assertEquals(1, succeeded);
        assertEquals(1, adapter.executions() - before);
        assertEquals(CaseStatus.ACTION_EXECUTED, controller.get(id).status());
    }
}
