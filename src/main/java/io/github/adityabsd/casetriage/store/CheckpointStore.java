package io.github.adityabsd.casetriage.store;

import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.CaseStatus;
import java.util.Optional;

/** Saves case state after every step, so a case can wait for approval and resume later. */
public interface CheckpointStore {

    void save(CaseRecord record);

    Optional<CaseRecord> find(String caseId);

    /**
     * Saves {@code next} only if the stored case still has status {@code expected}, as one atomic step.
     * This is what stops two approvals of the same case from both running the action.
     *
     * @return true if this call made the change, false if another request got there first
     */
    boolean compareAndSet(String caseId, CaseStatus expected, CaseRecord next);
}
