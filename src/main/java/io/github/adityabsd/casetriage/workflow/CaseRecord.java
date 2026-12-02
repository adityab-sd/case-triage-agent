package io.github.adityabsd.casetriage.workflow;

import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Classification;
import io.github.adityabsd.casetriage.domain.Draft;
import io.github.adityabsd.casetriage.domain.ProposedAction;
import java.util.List;

/**
 * Everything the workflow knows about one case. Immutable: each step returns a new copy,
 * which is saved as a checkpoint. Nullable fields are filled in as the case moves forward.
 */
public record CaseRecord(
        String caseId,
        String redactedText,
        CaseStatus status,
        Classification classification,
        List<ArticleHit> articles,
        List<String> logLines,
        Draft draft,
        ProposedAction proposedAction,
        String escalationReason,
        int toolCalls,
        int tokensUsed) {

    public CaseRecord {
        articles = articles == null ? List.of() : List.copyOf(articles);
        logLines = logLines == null ? List.of() : List.copyOf(logLines);
    }

    public static CaseRecord received(String caseId, String redactedText) {
        return new CaseRecord(caseId, redactedText, CaseStatus.RECEIVED, null, List.of(), List.of(),
                null, null, null, 0, 0);
    }

    CaseRecord withStatus(CaseStatus newStatus) {
        return new CaseRecord(caseId, redactedText, newStatus, classification, articles, logLines, draft,
                proposedAction, escalationReason, toolCalls, tokensUsed);
    }

    CaseRecord classified(Classification value, int tokens) {
        return new CaseRecord(caseId, redactedText, CaseStatus.CLASSIFIED, value, articles, logLines, draft,
                proposedAction, escalationReason, toolCalls, tokensUsed + tokens);
    }

    CaseRecord retrieved(List<ArticleHit> hits, List<String> logs, int calls) {
        return new CaseRecord(caseId, redactedText, CaseStatus.RETRIEVED, classification, hits, logs, draft,
                proposedAction, escalationReason, toolCalls + calls, tokensUsed);
    }

    CaseRecord drafted(Draft value, ProposedAction action, int tokens, int calls) {
        CaseStatus next = action == null ? CaseStatus.DRAFT_READY : CaseStatus.AWAITING_APPROVAL;
        return new CaseRecord(caseId, redactedText, next, classification, articles, logLines, value, action,
                escalationReason, toolCalls + calls, tokensUsed + tokens);
    }

    CaseRecord escalated(String reason) {
        return new CaseRecord(caseId, redactedText, CaseStatus.ESCALATED, classification, articles, logLines,
                draft, proposedAction, reason, toolCalls, tokensUsed);
    }

    /** Best retrieval score, or 0 when nothing was found. */
    public double bestScore() {
        return articles.isEmpty() ? 0.0 : articles.get(0).score();
    }
}
