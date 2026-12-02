package io.github.adityabsd.casetriage.tools;

import io.github.adityabsd.casetriage.domain.Article;
import io.github.adityabsd.casetriage.domain.ArticleHit;
import io.github.adityabsd.casetriage.domain.Category;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Scores each runbook by the share of its keywords that appear in the case,
 * plus a bonus when the runbook is for the predicted category. Scores run from 0 to 1.
 */
public final class KeywordKnowledgeSearch implements KnowledgeSearch {

    static final double CATEGORY_BONUS = 0.25;

    private final List<Article> articles;

    public KeywordKnowledgeSearch(List<Article> articles) {
        this.articles = List.copyOf(articles);
    }

    @Override
    public List<ArticleHit> search(String caseText, Category category, int limit) {
        Set<String> caseWords = Words.of(caseText);
        return articles.stream()
                .map(article -> new ArticleHit(article, score(caseWords, article, category)))
                .filter(hit -> hit.score() > 0)
                .sorted(Comparator.comparingDouble(ArticleHit::score).reversed()
                        .thenComparing(hit -> hit.article().id()))
                .limit(limit)
                .toList();
    }

    static double score(Set<String> caseWords, Article article, Category category) {
        Set<String> keywords = new HashSet<>();
        article.keywords().forEach(k -> keywords.addAll(Words.of(k)));
        if (keywords.isEmpty()) {
            return 0;
        }
        long matched = keywords.stream().filter(caseWords::contains).count();
        if (matched == 0) {
            return 0;
        }
        double score = (double) matched / keywords.size();
        if (article.category() == category) {
            score += CATEGORY_BONUS;
        }
        return Math.min(1.0, score);
    }
}
