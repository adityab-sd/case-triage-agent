package io.github.adityabsd.casetriage.model;

import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Category;
import io.github.adityabsd.casetriage.domain.Classification;
import io.github.adityabsd.casetriage.domain.Draft;
import io.github.adityabsd.casetriage.domain.Urgency;
import io.github.adityabsd.casetriage.tools.Words;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * No-model baseline. It classifies by keyword counts and drafts from a template.
 * Two jobs: the comparison point in the evaluation, and offline mode so the demo runs without an API key.
 */
public final class KeywordBaselineModel implements TriageModel {

    private static final Map<Category, Set<String>> KEYWORDS = new EnumMap<>(Map.of(
            Category.ACCESS_REQUEST, Set.of("access", "permission", "sandbox", "grant", "role", "folder", "request"),
            Category.INTEGRATION_FAILURE, Set.of("sync", "integration", "api", "webhook", "connector", "import",
                    "rate", "limit", "job"),
            Category.LOGIN_PROBLEM, Set.of("login", "log", "password", "locked", "lockout", "mfa", "sso",
                    "authenticator", "sign"),
            Category.ERROR_REPORT, Set.of("error", "exception", "500", "crash", "failed", "failing", "broken", "dashboard",
                    "automation", "flow")));

    private static final Set<String> URGENT = Set.of("urgent", "asap", "outage", "down", "blocked", "production");

    @Override
    public String name() {
        return "keyword-baseline";
    }

    @Override
    public ModelReply<Classification> classify(String delimitedCaseText) {
        Set<String> words = Words.of(delimitedCaseText);
        Map<Category, Integer> counts = new EnumMap<>(Category.class);
        KEYWORDS.forEach((category, keys) ->
                counts.put(category, (int) keys.stream().filter(words::contains).count()));

        Category best = Category.OTHER;
        int bestCount = 0;
        int total = 0;
        for (Map.Entry<Category, Integer> e : counts.entrySet()) {
            total += e.getValue();
            if (e.getValue() > bestCount) {
                best = e.getKey();
                bestCount = e.getValue();
            }
        }
        double confidence = total == 0 ? 0.0 : (double) bestCount / total;
        Urgency urgency = URGENT.stream().anyMatch(words::contains) ? Urgency.HIGH : Urgency.MEDIUM;
        return new ModelReply<>(new Classification(best, urgency, confidence), 0);
    }

    @Override
    public ModelReply<Draft> draft(
            String delimitedCaseText,
            Classification classification,
            List<ArticleHit> articles,
            List<String> logLines,
            Set<String> allowedActions) {
        ArticleHit top = articles.get(0);
        String reply = "Thanks for reaching out. This looks like a known issue covered by "
                + top.article().id() + " (" + top.article().title() + "). "
                + "We are following the steps in that article and will update you shortly.";
        return new ModelReply<>(new Draft(reply, List.of(top.article().id()), top.article().suggestedAction()), 0);
    }
}
