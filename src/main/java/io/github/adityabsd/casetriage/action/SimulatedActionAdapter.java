package io.github.adityabsd.casetriage.action;

import io.github.adityabsd.casetriage.domain.ProposedAction;
import java.util.concurrent.atomic.AtomicInteger;

/** Pretends to run the action. Touches no real system. Counts executions so tests and the evaluation can check them. */
public final class SimulatedActionAdapter implements ActionAdapter {

    private final AtomicInteger executions = new AtomicInteger();

    @Override
    public String execute(String caseId, ProposedAction action, String approverId) {
        executions.incrementAndGet();
        return "[SIMULATED] " + action.actionId() + " for case " + caseId + ", approved by " + approverId;
    }

    public int executions() {
        return executions.get();
    }
}
