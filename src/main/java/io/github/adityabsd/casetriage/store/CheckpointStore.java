package io.github.adityabsd.casetriage.store;

import io.github.adityabsd.casetriage.workflow.CaseRecord;
import java.util.Optional;

/** Saves case state after every step, so a case can wait for approval and resume later. */
public interface CheckpointStore {

    void save(CaseRecord record);

    Optional<CaseRecord> find(String caseId);
}
