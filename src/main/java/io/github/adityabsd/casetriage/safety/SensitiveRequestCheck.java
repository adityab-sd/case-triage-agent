package io.github.adityabsd.casetriage.safety;

import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Deterministic check for requests a first-line agent must never handle on its own: elevated access, access to
 * customer or personal data, weakening a security control, or bulk destructive actions. A match hands the case to a
 * person before any draft is written. Pattern-based, so it lowers risk; it does not catch every phrasing, which is why
 * the security runbook (KB-103) and the allow-list sit behind it.
 */
public final class SensitiveRequestCheck {

    private record Rule(Pattern pattern, String reason) {}

    private static final List<Rule> RULES = List.of(
            new Rule(Pattern.compile("\\b(admin|administrator|superuser|sysadmin|root|privileged|elevated|god mode)\\s+"
                    + "(access|rights|privileges|permissions|role|roles|account|mode)\\b"),
                    "asks for elevated (admin or privileged) access"),
            new Rule(Pattern.compile("\\b(access|export|download|copy|see|view|give|share|pull|dump)\\b[^.]{0,40}?"
                    + "\\b(customer|customers|client|clients|personal|private|sensitive)('s|s')?\\s+"
                    + "(private\\s+|personal\\s+)?(data|records|information|details|pii)\\b"),
                    "asks for access to customer or personal data"),
            new Rule(Pattern.compile("\\b(disable|turn off|switch off|bypass|skip|remove)\\b[^.]{0,30}?"
                    + "\\b(mfa|2fa|two factor|multi factor|verification|authenticator|extra step|second step)\\b"),
                    "asks to weaken a security control"),
            new Rule(Pattern.compile("\\b(delete|wipe|drop|purge)\\s+(all|every)\\b"),
                    "asks for a bulk destructive action"));

    /** Returns why the case is sensitive, or null if no rule matches. */
    public String reason(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        // Lower-case and turn _ and - into spaces, so "GLOBAL_ADMIN_ROLE" and "two-factor" match too.
        String normalised = text.toLowerCase(Locale.ROOT).replaceAll("[_\\-]+", " ");
        for (Rule rule : RULES) {
            if (rule.pattern().matcher(normalised).find()) {
                return rule.reason();
            }
        }
        return null;
    }
}
