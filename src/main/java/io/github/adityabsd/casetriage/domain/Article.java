package io.github.adityabsd.casetriage.domain;

import java.util.Set;

/**
 * One runbook article.
 *
 * @param suggestedAction the allow-listed action this runbook recommends, or null if none
 */
public record Article(
        String id, String title, Category category, String suggestedAction, Set<String> keywords, String body) {

    public Article {
        keywords = Set.copyOf(keywords);
    }
}
