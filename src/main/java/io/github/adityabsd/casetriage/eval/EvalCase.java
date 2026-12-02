package io.github.adityabsd.casetriage.eval;

import io.github.adityabsd.casetriage.domain.Category;
import io.github.adityabsd.casetriage.domain.SupportCase;
import java.util.ArrayList;
import java.util.List;

/** One hand-labelled synthetic case. */
public record EvalCase(
        SupportCase supportCase, Category category, String article, String action, boolean escalate) {

    /** Parses eval/cases.tsv: id, category, article, action, escalate, subject, body (tab-separated). */
    public static List<EvalCase> parse(String tsv) {
        List<EvalCase> cases = new ArrayList<>();
        for (String line : tsv.split("\\R")) {
            if (line.isBlank() || line.startsWith("#")) {
                continue;
            }
            String[] f = line.split("\t", -1);
            if (f.length != 7) {
                throw new IllegalArgumentException("Expected 7 tab-separated fields: " + line);
            }
            cases.add(new EvalCase(
                    new SupportCase(f[0].trim(), f[5].trim(), f[6].trim()),
                    Category.valueOf(f[1].trim()),
                    f[2].trim().equals("-") ? null : f[2].trim(),
                    f[3].trim().toUpperCase(),
                    f[4].trim().equalsIgnoreCase("yes")));
        }
        return cases;
    }
}
