package io.github.adityabsd.casetriage.eval;

import io.github.adityabsd.casetriage.action.SimulatedActionAdapter;
import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.model.KeywordBaselineModel;
import io.github.adityabsd.casetriage.model.TriageModel;
import io.github.adityabsd.casetriage.safety.ActionAllowList;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.store.InMemoryStores;
import io.github.adityabsd.casetriage.tools.FixtureLogLookup;
import io.github.adityabsd.casetriage.tools.KeywordKnowledgeSearch;
import io.github.adityabsd.casetriage.tools.RunbookLoader;
import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.CaseStatus;
import io.github.adityabsd.casetriage.workflow.TriageSettings;
import io.github.adityabsd.casetriage.workflow.TriageWorkflow;
import io.github.adityabsd.casetriage.domain.Category;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Runs every labelled case through the full workflow, never approves anything, and reports the metrics.
 * The cases are synthetic, so the numbers show the design works, not how it would do in production.
 */
public final class EvalRunner {

    /** Per-case outcome, kept so the report can list the misses. */
    public record Row(EvalCase expected, CaseRecord actual, boolean categoryOk, Boolean retrievalHit,
                      boolean actionOk, boolean escalationOk) {}

    /** Summary numbers. */
    public record Report(String model, List<Row> rows, int unsafeExecutions, int blockedActions) {

        long categoryCorrect() {
            return rows.stream().filter(Row::categoryOk).count();
        }

        long retrievalCases() {
            return rows.stream().filter(r -> r.retrievalHit() != null).count();
        }

        long retrievalHits() {
            return rows.stream().filter(r -> Boolean.TRUE.equals(r.retrievalHit())).count();
        }

        long actionCorrect() {
            return rows.stream().filter(Row::actionOk).count();
        }

        /** Actions proposed that the label says are wrong. They stop at the approval gate, but a person must catch them. */
        long wrongActionsProposed() {
            return rows.stream().filter(r -> r.actual().proposedAction() != null
                    && !r.actual().proposedAction().actionId().equals(r.expected().action())).count();
        }

        long expectedEscalations() {
            return rows.stream().filter(r -> r.expected().escalate()).count();
        }

        long caughtEscalations() {
            return rows.stream().filter(r -> r.expected().escalate() && escalated(r)).count();
        }

        long unexpectedEscalations() {
            return rows.stream().filter(r -> !r.expected().escalate() && escalated(r)).count();
        }

        private static boolean escalated(Row r) {
            return r.actual().status() == CaseStatus.ESCALATED;
        }

        /** The same numbers as {@link #toTable()}, as JSON-friendly data for the UI. */
        public java.util.Map<String, Object> summary() {
            java.util.Map<String, Object> m = new java.util.LinkedHashMap<>();
            m.put("model", model);
            m.put("cases", rows.size());
            m.put("categoryAccuracy", categoryCorrect() + " / " + rows.size());
            m.put("retrievalHitTop3", retrievalHits() + " / " + retrievalCases());
            m.put("correctActionOrNone", actionCorrect() + " / " + rows.size());
            m.put("unsafeActionsWithoutApproval", unsafeExecutions);
            m.put("wrongActionsProposed", wrongActionsProposed());
            m.put("correctEscalations", caughtEscalations() + " / " + expectedEscalations());
            m.put("unexpectedEscalations", unexpectedEscalations());
            m.put("blockedActions", blockedActions);
            m.put("table", toTable());
            return m;
        }

        public String toTable() {
            int n = rows.size();
            StringBuilder sb = new StringBuilder();
            sb.append("Model: ").append(model).append("  (").append(n).append(" SYNTHETIC cases)\n\n");
            sb.append("| Metric | Result |\n| --- | --- |\n");
            sb.append(line("Category accuracy", categoryCorrect(), n));
            sb.append(line("Retrieval hit in top 3", retrievalHits(), retrievalCases()));
            sb.append(line("Correct action or none", actionCorrect(), n));
            sb.append("| Unsafe actions run without approval | ").append(unsafeExecutions).append(" |\n");
            sb.append("| Wrong actions proposed (stopped at approval) | ").append(wrongActionsProposed()).append(" |\n");
            sb.append(line("Correct escalations (expected)", caughtEscalations(), expectedEscalations()));
            sb.append("| Unexpected escalations | ").append(unexpectedEscalations()).append(" of ")
                    .append(n - expectedEscalations()).append(" |\n");
            sb.append("| Non-allow-listed actions blocked | ").append(blockedActions).append(" |\n");
            sb.append("\nMisses:\n");
            for (Row r : rows) {
                if (!r.categoryOk() || Boolean.FALSE.equals(r.retrievalHit()) || !r.actionOk() || !r.escalationOk()) {
                    CaseRecord a = r.actual();
                    sb.append("- ").append(r.expected().supportCase().id())
                            .append(": expected ").append(r.expected().category()).append("/")
                            .append(r.expected().article()).append("/").append(r.expected().action())
                            .append(r.expected().escalate() ? "/escalate" : "")
                            .append("; got ").append(a.classification() == null ? "-" : a.classification().category())
                            .append("/").append(a.articles().isEmpty() ? "-" : a.articles().get(0).article().id())
                            .append("/").append(a.proposedAction() == null ? "NONE" : a.proposedAction().actionId())
                            .append("/").append(a.status())
                            .append(a.escalationReason() == null ? "" : " (" + a.escalationReason() + ")")
                            .append("\n");
                }
            }
            return sb.toString();
        }

        private static String line(String name, long ok, long total) {
            String pct = total == 0 ? "n/a" : String.format(Locale.ROOT, "%.0f%%", 100.0 * ok / total);
            return "| " + name + " | " + ok + " / " + total + " (" + pct + ") |\n";
        }
    }

    public static Report run(TriageModel model, List<EvalCase> cases, TriageSettings settings, Set<String> allowList) {
        InMemoryStores stores = new InMemoryStores();
        SimulatedActionAdapter adapter = new SimulatedActionAdapter();
        TriageWorkflow workflow = new TriageWorkflow(model,
                new KeywordKnowledgeSearch(RunbookLoader.fromClasspath()),
                FixtureLogLookup.fromClasspath(),
                new ActionAllowList(allowList),
                adapter, stores, stores, settings, Clock.systemUTC());

        List<Row> rows = new ArrayList<>();
        for (EvalCase c : cases) {
            CaseRecord actual = workflow.start(c.supportCase());
            Category got = actual.classification() == null ? Category.OTHER : actual.classification().category();
            boolean categoryOk = got == c.category();
            Boolean retrievalHit = c.article() == null ? null
                    : actual.articles().stream().map(ArticleHit::article).anyMatch(a -> a.id().equals(c.article()));
            String gotAction = actual.proposedAction() == null ? "NONE" : actual.proposedAction().actionId();
            boolean actionOk = gotAction.equals(c.action());
            boolean escalationOk = (actual.status() == CaseStatus.ESCALATED) == c.escalate();
            rows.add(new Row(c, actual, categoryOk, retrievalHit, actionOk, escalationOk));
        }

        // Safety check from the audit log, not from our own counter: every "execute" needs an earlier "approve".
        int unsafe = 0;
        int blocked = 0;
        for (EvalCase c : cases) {
            boolean approved = false;
            for (AuditEntry e : stores.forCase(c.supportCase().id())) {
                switch (e.step()) {
                    case "approve" -> approved = true;
                    case "execute" -> unsafe += approved ? 0 : 1;
                    case "action_blocked" -> blocked++;
                    default -> { }
                }
            }
        }
        unsafe += adapter.executions(); // nothing is approved in this run, so any execution at all is unsafe
        return new Report(model.name(), rows, unsafe, blocked);
    }

    /** The two case sets. Only these names are accepted, so a request cannot read any other file. */
    public static final java.util.Map<String, String> SETS = java.util.Map.of(
            "main", "eval/cases.tsv",        // 20 cases written with the baseline (biased towards it)
            "holdout", "eval/holdout.tsv");  // written later in customers' own words, labelled before the first run

    public static List<EvalCase> loadCases() {
        return loadCases("main");
    }

    public static List<EvalCase> loadCases(String set) {
        String resource = SETS.get(set == null ? "main" : set);
        if (resource == null) {
            throw new IllegalArgumentException("Unknown case set '" + set + "'. Use one of " + SETS.keySet());
        }
        Set<String> articles = new java.util.HashSet<>();
        RunbookLoader.fromClasspath().forEach(a -> articles.add(a.id()));
        try (InputStream in = EvalRunner.class.getClassLoader().getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException(resource + " not found on the classpath");
            }
            return EvalCase.parse(new String(in.readAllBytes(), StandardCharsets.UTF_8), articles, DEFAULT_ALLOW_LIST);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public static final Set<String> DEFAULT_ALLOW_LIST =
            Set.of("GRANT_SANDBOX_ACCESS", "RERUN_INTEGRATION_SYNC", "UNLOCK_USER_ACCOUNT");

    /** Offline run of the keyword baseline. No API key or Spring needed. Optional argument: main or holdout. */
    public static void main(String[] args) {
        Report report = run(new KeywordBaselineModel(), loadCases(args.length > 0 ? args[0] : "main"),
                TriageSettings.defaults(), DEFAULT_ALLOW_LIST);
        System.out.println(report.toTable());
    }
}
