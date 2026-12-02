package io.github.adityabsd.casetriage.store;

import java.util.List;

/** Append-only record of every step. */
public interface AuditLog {

    void append(AuditEntry entry);

    List<AuditEntry> forCase(String caseId);
}
