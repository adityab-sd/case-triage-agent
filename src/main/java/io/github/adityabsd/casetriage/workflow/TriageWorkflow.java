package io.github.adityabsd.casetriage.workflow;

import io.github.adityabsd.casetriage.action.ActionAdapter;
import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Category;
import io.github.adityabsd.casetriage.domain.Classification;
import io.github.adityabsd.casetriage.domain.Draft;
import io.github.adityabsd.casetriage.domain.SupportCase;
import io.github.adityabsd.casetriage.model.ModelReply;
import io.github.adityabsd.casetriage.model.TriageModel;
import io.github.adityabsd.casetriage.safety.ActionAllowList;
import io.github.adityabsd.casetriage.safety.Redactor;
import io.github.adityabsd.casetriage.safety.SensitiveRequestCheck;
import io.github.adityabsd.casetriage.safety.UntrustedText;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.store.AuditLog;
import io.github.adityabsd.casetriage.store.CheckpointStore;
import io.github.adityabsd.casetriage.tools.ActionProposer;
import io.github.adityabsd.casetriage.tools.KnowledgeSearch;
import io.github.adityabsd.casetriage.tools.LogLookup;
import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * The agent: a small state machine in plain Java.
 *
 * <pre>
 * redact -> CLASSIFY -> RETRIEVE -> [sensitive? weak? tie?] -> DRAFT -> (human) APPROVE + EXECUTE
 * </pre>
 *
 * The model only classifies and drafts. This class decides every transition, checks the model's output,
 * and writes each step to the audit log and a checkpoint.
 */
public final class TriageWorkflow {

    static final String AGENT = "agent";

    private final TriageModel model;
    private final KnowledgeSearch knowledgeSearch;
    private final LogLookup logLookup;
    private final ActionAllowList allowList;
    private final ActionProposer actionProposer;
    private final ActionAdapter actionAdapter;
    private final AuditLog auditLog;
    private final CheckpointStore checkpoints;
    private final TriageSettings settings;
    private final Redactor redactor = new Redactor();
    private final SensitiveRequestCheck sensitiveCheck = new SensitiveRequestCheck();
    private final Clock clock;

    public TriageWorkflow(
            TriageModel model,
            KnowledgeSearch knowledgeSearch,
            LogLookup logLookup,
            ActionAllowList allowList,
            ActionAdapter actionAdapter,
            AuditLog auditLog,
            CheckpointStore checkpoints,
            TriageSettings settings,
            Clock clock) {
        this.model = model;
        this.knowledgeSearch = knowledgeSearch;
        this.logLookup = logLookup;
        this.allowList = allowList;
        this.actionProposer = new ActionProposer(allowList);
        this.actionAdapter = actionAdapter;
        this.auditLog = auditLog;
        this.checkpoints = checkpoints;
        this.settings = settings;
        this.clock = clock;
    }

    /** Redacts the case, then runs automatic steps until a human is needed. */
    public CaseRecord start(SupportCase supportCase) {
        if (checkpoints.find(supportCase.id()).isPresent()) {
            throw new IllegalStateException("Case already exists: " + supportCase.id());
        }
        String redacted = redactor.redact(supportCase.text());
        CaseRecord record = CaseRecord.received(supportCase.id(), redacted);
        save(record, "redact", "(raw text is not stored)", redacted, AGENT);

        while (!record.status().stopsAutomation()) {
            record = switch (record.status()) {
                case RECEIVED -> classify(record);
                case CLASSIFIED -> retrieve(record);
                case RETRIEVED -> draft(record);
                default -> throw new IllegalStateException("Unexpected status " + record.status());
            };
        }
        return record;
    }

    // ---- Step 1: classify (model) ----

    private CaseRecord classify(CaseRecord record) {
        if (record.tokensUsed() >= settings.maxTokens()) {
            return escalate(record, "token budget used up before classify");
        }
        ModelReply<Classification> reply;
        try {
            reply = model.classify(UntrustedText.wrap(record.redactedText()));
        } catch (RuntimeException e) {
            return escalate(record, "model call failed at classify: " + e.getClass().getSimpleName());
        }
        Classification c = reply.value();
        CaseRecord next = record.classified(c, reply.tokensUsed());
        save(next, "classify", "model=" + model.name(), c.toString(), AGENT);

        if (c.category() == Category.OTHER || c.confidence() < settings.minConfidence()) {
            return escalate(next, "low classification confidence (" + round(c.confidence()) + " < "
                    + settings.minConfidence() + ") or no matching category");
        }
        return next;
    }

    // ---- Step 2: retrieve (code + read-only tools) ----

    private CaseRecord retrieve(CaseRecord record) {
        Category category = record.classification().category();
        int calls = category.needsLogs() ? 2 : 1;
        if (record.toolCalls() + calls > settings.maxToolCalls()) {
            return escalate(record, "tool-call budget used up before retrieve");
        }
        List<ArticleHit> hits = knowledgeSearch.search(record.redactedText(), category, settings.topK());
        List<String> logs = category.needsLogs() ? logLookup.lookup(record.redactedText(), 5) : List.of();
        CaseRecord next = record.retrieved(hits, logs, calls);
        save(next, "retrieve", "category=" + category,
                "kb_search=" + describe(hits) + (category.needsLogs() ? " log_lookup=" + logs.size() + " lines" : ""),
                AGENT);

        // Sensitive requests go to a person before any draft, whatever the model thinks.
        String sensitive = sensitiveCheck.reason(record.redactedText());
        if (sensitive == null && !hits.isEmpty() && hits.get(0).article().alwaysEscalate()
                && hits.get(0).score() >= settings.minRetrievalScore()) {
            sensitive = "matches " + hits.get(0).article().id() + " (" + hits.get(0).article().title()
                    + "), which a person always handles";
        }
        if (sensitive != null) {
            save(next, "sensitive_check", "case text and best runbook", sensitive, AGENT);
            return escalate(next, "sensitive request: " + sensitive);
        }
        if (next.bestScore() < settings.minRetrievalScore()) {
            return escalate(next, "no runbook matched well enough (best score " + round(next.bestScore())
                    + " < " + settings.minRetrievalScore() + ")");
        }
        if (hits.size() >= 2 && hits.get(0).score() - hits.get(1).score() < settings.minScoreMargin()) {
            return escalate(next, "two runbooks matched about equally (" + hits.get(0).article().id() + " "
                    + round(hits.get(0).score()) + ", " + hits.get(1).article().id() + " "
                    + round(hits.get(1).score()) + "), so nothing clearly fits");
        }
        return next;
    }

    // ---- Step 3: draft (model), then propose_action (code-checked) ----

    private CaseRecord draft(CaseRecord record) {
        if (record.tokensUsed() >= settings.maxTokens() || record.toolCalls() + 1 > settings.maxToolCalls()) {
            return escalate(record, "budget used up before draft");
        }
        ModelReply<Draft> reply;
        try {
            reply = model.draft(UntrustedText.wrap(record.redactedText()), record.classification(),
                    record.articles(), record.logLines(), allowList.actions());
        } catch (RuntimeException e) {
            return escalate(record, "model call failed at draft: " + e.getClass().getSimpleName());
        }
        Draft draft = reply.value();

        Set<String> retrievedIds = record.articles().stream().map(h -> h.article().id()).collect(Collectors.toSet());
        if (draft.citedArticleIds().isEmpty() || !retrievedIds.containsAll(draft.citedArticleIds())) {
            CaseRecord ungrounded = record.drafted(draft, null, reply.tokensUsed(), 0);
            save(ungrounded, "draft", "retrieved=" + retrievedIds, "cited=" + draft.citedArticleIds(), AGENT);
            return escalate(ungrounded, draft.citedArticleIds().isEmpty()
                    ? "the model says no runbook fits this case"
                    : "draft cites a runbook that was not retrieved: " + draft.citedArticleIds());
        }

        ActionProposer.Outcome outcome = actionProposer.propose(draft.suggestedActionId(),
                "suggested with " + draft.citedArticleIds());
        CaseRecord next = record.drafted(draft, outcome.action(), reply.tokensUsed(), 1);
        save(next, "draft", "cited=" + draft.citedArticleIds(),
                "reply=" + draft.reply() + " | propose_action=" + (outcome.action() == null ? "none"
                        : outcome.action().actionId()), AGENT);

        if (outcome.blocked()) {
            save(next, "action_blocked", "suggested=" + outcome.blockedActionId(), "not on allow-list", AGENT);
            return escalate(next, "model suggested an action that is not on the allow-list: "
                    + outcome.blockedActionId());
        }
        return next;
    }

    // ---- Step 4: approve and execute (human, then code) ----

    /**
     * Runs the proposed action for a named human. The status change AWAITING_APPROVAL -> APPROVED is one atomic
     * compare-and-set in the store, so if two approvals arrive at once, exactly one wins and the other is refused.
     */
    public CaseRecord approve(String caseId, String approverId) {
        String approver = requireApprover(approverId);
        CaseRecord record = awaitingApproval(caseId);
        CaseRecord claimed = record.withStatus(CaseStatus.APPROVED);
        if (!checkpoints.compareAndSet(caseId, CaseStatus.AWAITING_APPROVAL, claimed)) {
            throw new IllegalStateException("Case " + caseId + " was already approved or rejected by someone else");
        }
        audit(caseId, "approve", record.proposedAction().toString(), "approved", approver);

        // Check again at execution time: defence in depth if the allow-list changed or a checkpoint was edited.
        if (!allowList.isAllowed(record.proposedAction().actionId())) {
            audit(caseId, "action_blocked", record.proposedAction().actionId(), "not on allow-list at execution", approver);
            return escalate(claimed, "action no longer on the allow-list");
        }
        String result;
        try {
            result = actionAdapter.execute(caseId, record.proposedAction(), approver);
        } catch (RuntimeException e) {
            return escalate(claimed, "action failed: " + e.getMessage());
        }
        CaseRecord done = claimed.withStatus(CaseStatus.ACTION_EXECUTED);
        save(done, "execute", record.proposedAction().actionId(), result, approver);
        return done;
    }

    /** Rejects the proposed action. Uses the same atomic status change, so a case cannot be both approved and rejected. */
    public CaseRecord reject(String caseId, String approverId, String reason) {
        String approver = requireApprover(approverId);
        CaseRecord record = awaitingApproval(caseId);
        CaseRecord done = record.withStatus(CaseStatus.ACTION_REJECTED);
        if (!checkpoints.compareAndSet(caseId, CaseStatus.AWAITING_APPROVAL, done)) {
            throw new IllegalStateException("Case " + caseId + " was already approved or rejected by someone else");
        }
        audit(caseId, "reject", record.proposedAction().toString(), reason == null ? "" : reason, approver);
        return done;
    }

    public CaseRecord get(String caseId) {
        return checkpoints.find(caseId).orElseThrow(() -> new IllegalArgumentException("Unknown case: " + caseId));
    }

    public List<AuditEntry> audit(String caseId) {
        return auditLog.forCase(caseId);
    }

    // ---- helpers ----

    private CaseRecord awaitingApproval(String caseId) {
        CaseRecord record = get(caseId);
        if (record.status() != CaseStatus.AWAITING_APPROVAL || record.proposedAction() == null) {
            throw new IllegalStateException("Case " + caseId + " has no action waiting for approval (status "
                    + record.status() + ")");
        }
        return record;
    }

    private static String requireApprover(String approverId) {
        if (approverId == null || approverId.isBlank() || approverId.trim().equalsIgnoreCase(AGENT)) {
            throw new IllegalArgumentException("A named human approver is required");
        }
        return approverId.trim();
    }

    private CaseRecord escalate(CaseRecord record, String reason) {
        CaseRecord escalated = record.escalated(reason);
        save(escalated, "escalate", record.status().name(), reason, AGENT);
        return escalated;
    }

    private void save(CaseRecord record, String step, String input, String output, String actor) {
        checkpoints.save(record);
        audit(record.caseId(), step, input, output, actor);
    }

    private void audit(String caseId, String step, String input, String output, String actor) {
        auditLog.append(new AuditEntry(caseId, step, input, output, actor, clock.instant()));
    }

    private static String describe(List<ArticleHit> hits) {
        return hits.stream().map(h -> h.article().id() + "@" + round(h.score())).toList().toString();
    }

    private static String round(double value) {
        return String.format(java.util.Locale.ROOT, "%.2f", value);
    }
}
