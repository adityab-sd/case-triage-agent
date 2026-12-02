package io.github.adityabsd.casetriage.domain;

/** A search result: an article id and its score from 0 to 1. */
public record ArticleHit(Article article, double score) {}
