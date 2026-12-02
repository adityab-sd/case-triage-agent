package io.github.adityabsd.casetriage.store;

import java.time.Instant;

/**
 * One row of the audit log.
 *
 * @param input redacted input of the step; raw case text is never stored
 * @param actor "agent" for automatic steps, otherwise the human approver id
 */
public record AuditEntry(String caseId, String step, String input, String output, String actor, Instant at) {}
