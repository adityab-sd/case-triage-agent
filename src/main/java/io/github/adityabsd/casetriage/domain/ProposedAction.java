package io.github.adityabsd.casetriage.domain;

/** An action from the allow-list that waits for a human. It is never executed by the agent itself. */
public record ProposedAction(String actionId, String reason) {}
