package io.github.adityabsd.casetriage.eval;

import io.github.adityabsd.casetriage.domain.Category;
import io.github.adityabsd.casetriage.domain.SupportCase;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** One hand-labelled synthetic case. */
public record EvalCase(
        SupportCase supportCase, Category category, String article, String action, boolean escalate) {

    /**
     * Parses a case file: id, category, article, action, escalate, subject, body (tab-separated).
     * Mistakes are reported with their line number, since these files are written by hand.
     *
     * @param articles valid runbook ids; "-" is always allowed and means "no correct runbook"
     * @param actions valid action ids; "NONE" is always allowed
     */
    public static List<EvalCase> parse(String tsv, Set<String> articles, Set<String> actions) {
        List<EvalCase> cases = new ArrayList<>();
        Set<String> ids = new HashSet<>();
        String[] lines = tsv.split("\\R");
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i];
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            int n = i + 1;
            String[] f = line.split("\t", -1);
            if (f.length != 7) {
                throw bad(n, "expected 7 fields separated by tab characters, found " + f.length
                        + ". If your editor turned tabs into spaces, use a spreadsheet and save as tab-delimited text");
            }
            String id = f[0].trim();
            if (id.isEmpty() || !ids.add(id)) {
                throw bad(n, "case id '" + id + "' is empty or used twice");
            }
            Category category;
            try {
                category = Category.valueOf(f[1].trim());
            } catch (IllegalArgumentException e) {
                throw bad(n, "unknown category '" + f[1].trim() + "'. Use one of " + Arrays.toString(Category.values()));
            }
            String article = f[2].trim();
            if (!article.equals("-") && !articles.contains(article)) {
                throw bad(n, "unknown runbook '" + article + "'. Use one of " + articles + " or -");
            }
            String action = f[3].trim().toUpperCase();
            if (!action.equals("NONE") && !actions.contains(action)) {
                throw bad(n, "unknown action '" + action + "'. Use one of " + actions + " or NONE");
            }
            String escalate = f[4].trim().toLowerCase();
            if (!escalate.equals("yes") && !escalate.equals("no")) {
                throw bad(n, "escalate must be yes or no, found '" + f[4].trim() + "'");
            }
            if (f[6].trim().isEmpty()) {
                throw bad(n, "the case text (last column) is empty");
            }
            cases.add(new EvalCase(new SupportCase(id, f[5].trim(), f[6].trim()), category,
                    article.equals("-") ? null : article, action, escalate.equals("yes")));
        }
        return cases;
    }

    private static IllegalArgumentException bad(int line, String message) {
        return new IllegalArgumentException("Case file line " + line + ": " + message);
    }
}
