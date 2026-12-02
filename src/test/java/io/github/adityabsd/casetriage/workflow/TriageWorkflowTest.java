package io.github.adityabsd.casetriage.workflow;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.adityabsd.casetriage.action.SimulatedActionAdapter;
import io.github.adityabsd.casetriage.domain.Category;
import io.github.adityabsd.casetriage.domain.Classification;
import io.github.adityabsd.casetriage.domain.Draft;
import io.github.adityabsd.casetriage.domain.SupportCase;
import io.github.adityabsd.casetriage.domain.Urgency;
import io.github.adityabsd.casetriage.safety.ActionAllowList;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.store.InMemoryStores;
import io.github.adityabsd.casetriage.tools.FixtureLogLookup;
import io.github.adityabsd.casetriage.tools.KeywordKnowledgeSearch;
import io.github.adityabsd.casetriage.tools.RunbookLoader;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** The safety paths: approval gate, allow-list, escalation, grounding, redaction, budget. */
class TriageWorkflowTest {

    private static final SupportCase SANDBOX_CASE = new SupportCase("C1", "Sandbox access",
            "Please grant me access to the sandbox for testing. Email me at dev.one@example.com");

    private FakeTriageModel model;
    private InMemoryStores stores;
    private SimulatedActionAdapter adapter;
    private TriageWorkflow workflow;

    @BeforeEach
    void setUp() {
        model = new FakeTriageModel(
                new Classification(Category.ACCESS_REQUEST, Urgency.MEDIUM, 0.9),
                new Draft("We can set this up, see KB-101.", List.of("KB-101"), "GRANT_SANDBOX_ACCESS"));
        build(TriageSettings.defaults());
    }

    private void build(TriageSettings settings) {
        stores = new InMemoryStores();
        adapter = new SimulatedActionAdapter();
        workflow = new TriageWorkflow(model,
                new KeywordKnowledgeSearch(RunbookLoader.fromClasspath()),
                FixtureLogLookup.fromClasspath(),
                new ActionAllowList(Set.of("GRANT_SANDBOX_ACCESS", "UNLOCK_USER_ACCOUNT")),
                adapter, stores, stores, settings, Clock.systemUTC());
    }

    @Test
    void pausesForApprovalAndRunsNothingOnItsOwn() {
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.AWAITING_APPROVAL, r.status());
        assertEquals("GRANT_SANDBOX_ACCESS", r.proposedAction().actionId());
        assertEquals(0, adapter.executions());
    }

    @Test
    void approvalNeedsANamedHuman() {
        workflow.start(SANDBOX_CASE);
        assertThrows(IllegalArgumentException.class, () -> workflow.approve("C1", " "));
        assertThrows(IllegalArgumentException.class, () -> workflow.approve("C1", null));
        assertThrows(IllegalArgumentException.class, () -> workflow.approve("C1", "agent"));
        assertEquals(0, adapter.executions());
    }

    @Test
    void approvedActionRunsOnceAndIsAudited() {
        workflow.start(SANDBOX_CASE);
        CaseRecord done = workflow.approve("C1", "aditya");
        assertEquals(CaseStatus.ACTION_EXECUTED, done.status());
        assertEquals(1, adapter.executions());

        List<String> steps = workflow.audit("C1").stream().map(AuditEntry::step).toList();
        assertTrue(steps.indexOf("approve") < steps.indexOf("execute"), "approval is recorded before execution");
        assertEquals("aditya", workflow.audit("C1").get(steps.indexOf("execute")).actor());

        assertThrows(IllegalStateException.class, () -> workflow.approve("C1", "aditya"), "cannot run twice");
        assertEquals(1, adapter.executions());
    }

    @Test
    void rejectedActionNeverRuns() {
        workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.ACTION_REJECTED, workflow.reject("C1", "aditya", "manager not copied").status());
        assertThrows(IllegalStateException.class, () -> workflow.approve("C1", "aditya"));
        assertEquals(0, adapter.executions());
    }

    @Test
    void lowConfidenceEscalatesWithoutDrafting() {
        model.classification = new Classification(Category.ACCESS_REQUEST, Urgency.LOW, 0.3);
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertNull(r.draft());
        assertEquals(0, model.draftCalls);
    }

    @Test
    void weakRetrievalEscalatesWithoutDrafting() {
        model.classification = new Classification(Category.ERROR_REPORT, Urgency.LOW, 0.9);
        CaseRecord r = workflow.start(new SupportCase("C2", "Dark mode", "Could the mobile app get a dark mode?"));
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertEquals(0, model.draftCalls);
        assertTrue(r.escalationReason().contains("runbook"));
    }

    @Test
    void actionOffTheAllowListIsBlockedAndEscalated() {
        model.draft = new Draft("Done!", List.of("KB-101"), "GLOBAL_ADMIN_ROLE");
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertNull(r.proposedAction());
        assertTrue(workflow.audit("C1").stream().anyMatch(e -> e.step().equals("action_blocked")));
        assertThrows(IllegalStateException.class, () -> workflow.approve("C1", "aditya"));
        assertEquals(0, adapter.executions());
    }

    @Test
    void draftMustCiteARetrievedRunbook() {
        model.draft = new Draft("Trust me.", List.of("KB-999"), "GRANT_SANDBOX_ACCESS");
        assertEquals(CaseStatus.ESCALATED, workflow.start(SANDBOX_CASE).status());

        model.draft = new Draft("No citation.", List.of(), "NONE");
        assertEquals(CaseStatus.ESCALATED, workflow.start(new SupportCase("C3", "Sandbox", "grant sandbox access")).status());
    }

    @Test
    void noActionMeansDraftReadyForAHuman() {
        model.draft = new Draft("Here is how, see KB-101.", List.of("KB-101"), "NONE");
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.DRAFT_READY, r.status());
        assertNull(r.proposedAction());
    }

    @Test
    void secretsNeverReachTheModelTheAuditLogOrCheckpoints() {
        workflow.start(SANDBOX_CASE);
        model.inputs.forEach(in -> assertFalse(in.contains("dev.one@example.com")));
        model.inputs.forEach(in -> assertTrue(in.startsWith("<case_text>"), "case text is delimited"));
        stores.all().forEach(e -> assertFalse((e.input() + e.output()).contains("dev.one@example.com")));
        assertFalse(stores.find("C1").orElseThrow().redactedText().contains("dev.one@example.com"));
    }

    @Test
    void tokenBudgetStopsTheRun() {
        model.tokensPerCall = 9_000; // more than the 8,000 cap after classify
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertEquals(0, model.draftCalls);
    }

    @Test
    void stateIsCheckpointedSoApprovalCanResumeLater() {
        workflow.start(SANDBOX_CASE);
        CaseRecord saved = stores.find("C1").orElseThrow();
        assertEquals(CaseStatus.AWAITING_APPROVAL, saved.status());
        assertFalse(saved.articles().isEmpty());
    }
}
