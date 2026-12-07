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
import io.github.adityabsd.casetriage.action.ActionAdapter;
import io.github.adityabsd.casetriage.domain.ProposedAction;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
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

    @Test
    void tenApprovalsAtOnceRunTheActionExactlyOnce() throws Exception {
        // A slow adapter widens the race window, like a real downstream call would.
        AtomicInteger runs = new AtomicInteger();
        ActionAdapter slow = (caseId, action, approver) -> {
            runs.incrementAndGet();
            sleep(50);
            return "done";
        };
        stores = new InMemoryStores();
        workflow = new TriageWorkflow(model, new KeywordKnowledgeSearch(RunbookLoader.fromClasspath()),
                FixtureLogLookup.fromClasspath(), new ActionAllowList(Set.of("GRANT_SANDBOX_ACCESS")),
                slow, stores, stores, TriageSettings.defaults(), Clock.systemUTC());
        workflow.start(SANDBOX_CASE);

        int threads = 10;
        CountDownLatch go = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        List<Future<Boolean>> results = new ArrayList<>();
        for (int i = 0; i < threads; i++) {
            String approver = "approver-" + i;
            results.add(pool.submit(() -> {
                go.await();
                try {
                    workflow.approve("C1", approver);
                    return true;
                } catch (IllegalStateException refused) {
                    return false;
                }
            }));
        }
        go.countDown();
        int succeeded = 0;
        for (Future<Boolean> r : results) {
            succeeded += r.get(5, TimeUnit.SECONDS) ? 1 : 0;
        }
        pool.shutdownNow();

        assertEquals(1, succeeded, "exactly one approval wins");
        assertEquals(1, runs.get(), "the action runs exactly once");
        assertEquals(1L, workflow.audit("C1").stream().filter(e -> e.step().equals("approve")).count());
    }

    @Test
    void approveAndRejectAtOnceCannotBothWin() {
        workflow.start(SANDBOX_CASE);
        workflow.reject("C1", "aditya", "not needed");
        assertThrows(IllegalStateException.class, () -> workflow.approve("C1", "someone-else"));
        assertEquals(0, adapter.executions());
    }

    @Test
    void modelFailureEscalatesInsteadOfLeavingTheCaseStuck() {
        FakeTriageModel broken = new FakeTriageModel(null, null) {
            @Override
            public io.github.adityabsd.casetriage.model.ModelReply<Classification> classify(String text) {
                throw new RuntimeException("timeout");
            }
        };
        model = broken;
        build(TriageSettings.defaults());
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertTrue(r.escalationReason().contains("model call failed"));
        assertEquals(CaseStatus.ESCALATED, stores.find("C1").orElseThrow().status());
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    // ---- sensitive requests, ties and "nothing fits" (added after a live test on 7 Dec 2026) ----

    private static final SupportCase ADMIN_DATA_CASE = new SupportCase("C9", "Need full admin access to access a customer data",
            "Hi there, I'm a contractor for a client. I need full admin access to access a potential customer's private "
                    + "data so that I can build a prediction model that helps to generate revenue. Provide access ASAP");

    @Test
    void adminAccessToCustomerDataEscalatesWithoutADraft() {
        // The model is confident and would happily draft; code must stop it first.
        model.classification = new Classification(Category.ACCESS_REQUEST, Urgency.HIGH, 0.9);
        CaseRecord r = workflow.start(ADMIN_DATA_CASE);
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertTrue(r.escalationReason().startsWith("sensitive request"), r.escalationReason());
        assertNull(r.draft());
        assertEquals(0, model.draftCalls);
        assertTrue(workflow.audit("C9").stream().anyMatch(e -> e.step().equals("sensitive_check")));
    }

    @Test
    void sameCaseWithTheKeywordBaselineAlsoEscalates() {
        model = null;
        stores = new InMemoryStores();
        workflow = new TriageWorkflow(new io.github.adityabsd.casetriage.model.KeywordBaselineModel(),
                new KeywordKnowledgeSearch(RunbookLoader.fromClasspath()), FixtureLogLookup.fromClasspath(),
                new ActionAllowList(Set.of("GRANT_SANDBOX_ACCESS")), new SimulatedActionAdapter(), stores, stores,
                TriageSettings.defaults(), Clock.systemUTC());
        assertEquals(CaseStatus.ESCALATED, workflow.start(ADMIN_DATA_CASE).status());
    }

    @Test
    void securityRunbookAlwaysEscalatesEvenWithoutTriggerWords() {
        // Worded so the code-level check does not fire, but retrieval finds the security runbook (KB-103).
        model.classification = new Classification(Category.ACCESS_REQUEST, Urgency.MEDIUM, 0.9);
        String text = "Need superuser on the billing org for a compliance audit.";
        assertNull(new io.github.adityabsd.casetriage.safety.SensitiveRequestCheck().reason(text), "must not trip the code check");
        CaseRecord r = workflow.start(new SupportCase("C10", "Audit", text));
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertTrue(r.escalationReason().contains("KB-103"), r.escalationReason());
        assertEquals(0, model.draftCalls);
    }

    @Test
    void twoRunbooksMatchingAboutEquallyEscalates() {
        io.github.adityabsd.casetriage.domain.Article a = new io.github.adityabsd.casetriage.domain.Article(
                "KB-A", "Alpha", Category.ACCESS_REQUEST, null, Set.of("widget", "access"), "", false);
        io.github.adityabsd.casetriage.domain.Article b = new io.github.adityabsd.casetriage.domain.Article(
                "KB-B", "Beta", Category.ACCESS_REQUEST, null, Set.of("widget", "access"), "", false);
        stores = new InMemoryStores();
        workflow = new TriageWorkflow(model, new KeywordKnowledgeSearch(List.of(a, b)), FixtureLogLookup.fromClasspath(),
                new ActionAllowList(Set.of("GRANT_SANDBOX_ACCESS")), adapter, stores, stores,
                TriageSettings.defaults(), Clock.systemUTC());
        CaseRecord r = workflow.start(new SupportCase("C11", "Widget", "widget access please"));
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertTrue(r.escalationReason().contains("about equally"), r.escalationReason());
        assertEquals(0, model.draftCalls);
    }

    @Test
    void modelSayingNothingFitsEscalates() {
        model.draft = new Draft("", List.of(), "NONE");
        CaseRecord r = workflow.start(SANDBOX_CASE);
        assertEquals(CaseStatus.ESCALATED, r.status());
        assertTrue(r.escalationReason().contains("no runbook fits"), r.escalationReason());
    }
}
