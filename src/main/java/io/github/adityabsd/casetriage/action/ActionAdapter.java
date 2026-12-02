package io.github.adityabsd.casetriage.action;

import io.github.adityabsd.casetriage.domain.ProposedAction;

/**
 * Runs an approved action. The prototype uses {@link SimulatedActionAdapter}.
 * A real version could call an internal Java service or an Apex REST endpoint; that is a plan, not built.
 */
public interface ActionAdapter {

    /** Returns a short description of what happened. Only called by the workflow after recorded approval. */
    String execute(String caseId, ProposedAction action, String approverId);
}
