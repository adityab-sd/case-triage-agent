package io.github.adityabsd.casetriage.safety;

import java.util.List;
import java.util.regex.Pattern;

/**
 * Removes secrets and emails from case text before it reaches the model or the audit log.
 * Pattern-based, so it is a best effort: it lowers risk, it does not remove it.
 */
public final class Redactor {

    private record Rule(Pattern pattern, String replacement) {}

    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("-----BEGIN [A-Z ]*PRIVATE KEY-----[\\s\\S]*?-----END [A-Z ]*PRIVATE KEY-----"),
                    "[REDACTED_PRIVATE_KEY]"),
            new Rule(Pattern.compile("\\beyJ[A-Za-z0-9_-]{8,}\\.eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]{8,}\\b"),
                    "[REDACTED_JWT]"),
            new Rule(Pattern.compile("(?i)\\bBearer\\s+[A-Za-z0-9\\-._~+/]+=*"), "Bearer [REDACTED_TOKEN]"),
            new Rule(Pattern.compile("\\b(?:AKIA|ASIA)[0-9A-Z]{16}\\b"), "[REDACTED_AWS_KEY]"),
            new Rule(Pattern.compile("\\b(?:sk-[A-Za-z0-9_-]{12,}|ghp_[A-Za-z0-9]{16,}|gsk_[A-Za-z0-9]{16,}"
                    + "|xox[baprs]-[A-Za-z0-9-]{10,}|AIza[0-9A-Za-z_-]{20,})\\b"), "[REDACTED_TOKEN]"),
            new Rule(Pattern.compile("(?i)\\b(password|passwd|secret|api_key|apikey|access_token|client_secret)"
                    + "(\\s*[:=]\\s*['\"]?)([^'\"\\s,;]+)"), "$1$2[REDACTED_SECRET]"),
            new Rule(Pattern.compile("\\b[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}\\b"), "[REDACTED_EMAIL]"));

    public String redact(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        String cleaned = text;
        for (Rule rule : RULES) {
            cleaned = rule.pattern().matcher(cleaned).replaceAll(rule.replacement());
        }
        return cleaned;
    }
}
