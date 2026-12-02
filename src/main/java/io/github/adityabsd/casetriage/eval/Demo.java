package io.github.adityabsd.casetriage.eval;

import io.github.adityabsd.casetriage.action.SimulatedActionAdapter;
import io.github.adityabsd.casetriage.domain.SupportCase;
import io.github.adityabsd.casetriage.model.KeywordBaselineModel;
import io.github.adityabsd.casetriage.model.TriageModel;
import io.github.adityabsd.casetriage.safety.ActionAllowList;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.store.InMemoryStores;
import io.github.adityabsd.casetriage.tools.FixtureLogLookup;
import io.github.adityabsd.casetriage.tools.KeywordKnowledgeSearch;
import io.github.adityabsd.casetriage.tools.RunbookLoader;
import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.TriageSettings;
import io.github.adityabsd.casetriage.workflow.TriageWorkflow;
import java.io.PrintStream;
import java.time.Clock;
import java.util.Set;

/** One case end to end on the command line: triage, pause for approval, approve, print the audit log. */
public final class Demo {

    private Demo() {}

    public static void run(TriageModel model, TriageSettings settings, Set<String> allowList, PrintStream out) {
        InMemoryStores stores = new InMemoryStores();
        TriageWorkflow workflow = new TriageWorkflow(model,
                new KeywordKnowledgeSearch(RunbookLoader.fromClasspath()), FixtureLogLookup.fromClasspath(),
                new ActionAllowList(allowList), new SimulatedActionAdapter(), stores, stores, settings,
                Clock.systemUTC());

        SupportCase demoCase = new SupportCase("DEMO-1", "Locked out before a customer call",
                "I typed my password wrong too many times and my account is locked. "
                        + "Reach me at sam.k@example.com. password=Hunter2!");
        out.println("== Case in (simulated): " + demoCase.subject());

        CaseRecord record = workflow.start(demoCase);
        out.println("== Agent stopped at: " + record.status());
        out.println("   classification: " + record.classification());
        if (record.draft() != null) {
            out.println("   draft reply: " + record.draft().reply());
        }
        out.println("   proposed action: " + record.proposedAction());

        if (record.proposedAction() != null) {
            try {
                workflow.approve(demoCase.id(), " ");
            } catch (IllegalArgumentException e) {
                out.println("== Approval with no approver refused: " + e.getMessage());
            }
            record = workflow.approve(demoCase.id(), "demo-approver");
            out.println("== After human approval: " + record.status());
        }

        out.println("== Audit log (redacted):");
        for (AuditEntry e : workflow.audit(demoCase.id())) {
            out.println("   " + e.step() + " | " + e.actor() + " | in: " + e.input() + " | out: " + e.output());
        }
    }

    /** Offline demo with the keyword baseline. */
    public static void main(String[] args) {
        run(new KeywordBaselineModel(), TriageSettings.defaults(), EvalRunner.DEFAULT_ALLOW_LIST, System.out);
    }
}
