package io.github.adityabsd.casetriage.tools;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Category;
import java.util.List;
import org.junit.jupiter.api.Test;

class KeywordKnowledgeSearchTest {

    private final KeywordKnowledgeSearch search = new KeywordKnowledgeSearch(RunbookLoader.fromClasspath());

    @Test
    void findsTheSandboxRunbookFirst() {
        List<ArticleHit> hits = search.search("Please grant me access to the sandbox", Category.ACCESS_REQUEST, 3);
        assertEquals("KB-101", hits.get(0).article().id());
        assertTrue(hits.size() <= 3);
        assertTrue(hits.get(0).score() <= 1.0);
    }

    @Test
    void unrelatedTextFindsNothingStrong() {
        List<ArticleHit> hits = search.search("Who do I talk to about dark mode?", Category.OTHER, 3);
        assertTrue(hits.isEmpty() || hits.get(0).score() < 0.35);
    }
}
