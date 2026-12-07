package io.github.adityabsd.casetriage.app;

import io.github.adityabsd.casetriage.workflow.TriageSettings;
import java.util.Set;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Everything configurable lives under "triage" in application.yml. */
@ConfigurationProperties(prefix = "triage")
public record TriageProperties(
        String mode,
        Model model,
        double minConfidence,
        double minRetrievalScore,
        int maxToolCalls,
        int maxTokens,
        int topK,
        double minScoreMargin,
        Set<String> allowedActions,
        String corsAllowedOrigins) {

    /** One model setting, used when useLlm() is true. */
    public record Model(String baseUrl, String apiKey, String name) {}

    /** "llm" forces the model; "auto" (default) uses it only when an API key is set. */
    public boolean useLlm() {
        if ("llm".equalsIgnoreCase(mode)) {
            return true;
        }
        return "auto".equalsIgnoreCase(mode) && model != null && model.apiKey() != null && !model.apiKey().isBlank();
    }

    public TriageSettings settings() {
        return new TriageSettings(minConfidence, minRetrievalScore, maxToolCalls, maxTokens, topK, minScoreMargin);
    }
}
