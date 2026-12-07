package io.github.adityabsd.casetriage.domain;

import java.util.Set;

/**
 * One runbook article.
 *
 * @param suggestedAction the allow-listed action this runbook recommends, or null if none
 * @param alwaysEscalate when this is the best match, the case goes to a person before any draft (e.g. security)
 */
public record Article(
        String id, String title, Category category, String suggestedAction, Set<String> keywords, String body,
        boolean alwaysEscalate) {

    public Article {
        keywords = Set.copyOf(keywords);
    }
}
