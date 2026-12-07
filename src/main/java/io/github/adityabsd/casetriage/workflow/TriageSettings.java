package io.github.adityabsd.casetriage.workflow;

/**
 * All thresholds in one place (bound from application.yml in the app).
 *
 * @param minConfidence below this classification confidence the case is escalated
 * @param minRetrievalScore below this best runbook score the case is escalated
 * @param maxToolCalls cap on tool calls per case
 * @param maxTokens cap on model tokens per case
 * @param topK how many runbooks kb_search returns
 * @param minScoreMargin if the best two runbooks score closer than this, nothing clearly fits, so escalate
 */
public record TriageSettings(
        double minConfidence, double minRetrievalScore, int maxToolCalls, int maxTokens, int topK,
        double minScoreMargin) {

    public static TriageSettings defaults() {
        return new TriageSettings(0.6, 0.35, 4, 8_000, 3, 0.05);
    }
}
