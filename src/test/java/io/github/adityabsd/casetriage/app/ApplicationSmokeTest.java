package io.github.adityabsd.casetriage.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.CaseStatus;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

/** Loads the real Spring wiring with SQLite and checks that a case survives a save/load round trip. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:sqlite:target/smoke-test.db",
        "triage.mode=baseline"})
class ApplicationSmokeTest {

    @Autowired
    TriageController controller;

    @Test
    void caseIsSavedPausedApprovedAndAudited() {
        String id = "SMOKE-" + UUID.randomUUID();
        CaseRecord started = controller.submit(new TriageController.NewCase(id, "Locked out",
                "My account is locked after too many failed login attempts. Email me at a.b@example.com"));
        assertEquals(CaseStatus.AWAITING_APPROVAL, started.status());

        CaseRecord reloaded = controller.get(id); // read back from the checkpoints table
        assertEquals(started.proposedAction(), reloaded.proposedAction());

        CaseRecord done = controller.approve(id, new TriageController.Decision("aditya", null));
        assertEquals(CaseStatus.ACTION_EXECUTED, done.status());
        assertTrue(controller.audit(id).stream().map(AuditEntry::step).anyMatch("execute"::equals));
        assertTrue(controller.audit(id).stream().noneMatch(e -> (e.input() + e.output()).contains("a.b@example.com")));
    }
}
