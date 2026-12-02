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
        Set<String> allowedActions) {

    /** One model setting. mode=baseline needs no key; mode=llm uses this. */
    public record Model(String baseUrl, String apiKey, String name) {}

    public boolean useLlm() {
        return "llm".equalsIgnoreCase(mode);
    }

    public TriageSettings settings() {
        return new TriageSettings(minConfidence, minRetrievalScore, maxToolCalls, maxTokens, topK);
    }
}
