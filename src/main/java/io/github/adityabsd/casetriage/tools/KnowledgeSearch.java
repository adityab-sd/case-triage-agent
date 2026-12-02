package io.github.adityabsd.casetriage.tools;

import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Category;
import java.util.List;

/** The kb_search tool. Read-only. Embeddings could replace the keyword version without touching callers. */
public interface KnowledgeSearch {

    List<ArticleHit> search(String caseText, Category category, int limit);
}
