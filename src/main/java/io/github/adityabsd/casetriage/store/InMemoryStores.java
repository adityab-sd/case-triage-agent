package io.github.adityabsd.casetriage.store;

import io.github.adityabsd.casetriage.workflow.CaseRecord;
import io.github.adityabsd.casetriage.workflow.CaseStatus;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

/** In-memory audit log and checkpoints, for tests and the evaluation run. The app uses SQLite. */
public final class InMemoryStores implements AuditLog, CheckpointStore {

    private final List<AuditEntry> entries = new CopyOnWriteArrayList<>();
    private final Map<String, CaseRecord> checkpoints = new ConcurrentHashMap<>();

    @Override
    public void append(AuditEntry entry) {
        entries.add(entry);
    }

    @Override
    public List<AuditEntry> forCase(String caseId) {
        return entries.stream().filter(e -> e.caseId().equals(caseId)).toList();
    }

    public List<AuditEntry> all() {
        return List.copyOf(entries);
    }

    @Override
    public void save(CaseRecord record) {
        checkpoints.put(record.caseId(), record);
    }

    @Override
    public Optional<CaseRecord> find(String caseId) {
        return Optional.ofNullable(checkpoints.get(caseId));
    }

    @Override
    public boolean compareAndSet(String caseId, CaseStatus expected, CaseRecord next) {
        boolean[] changed = {false};
        checkpoints.computeIfPresent(caseId, (id, current) -> { // atomic per key in ConcurrentHashMap
            if (current.status() != expected) {
                return current;
            }
            changed[0] = true;
            return next;
        });
        return changed[0];
    }
}
