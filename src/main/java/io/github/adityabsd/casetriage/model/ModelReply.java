package io.github.adityabsd.casetriage.model;

/** A model answer plus the tokens it cost, so the workflow can enforce its budget. */
public record ModelReply<T>(T value, int tokensUsed) {}
