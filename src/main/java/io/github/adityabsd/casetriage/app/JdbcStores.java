package io.github.adityabsd.casetriage.app;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.adityabsd.casetriage.store.AuditEntry;
import io.github.adityabsd.casetriage.store.AuditLog;
import io.github.adityabsd.casetriage.store.CheckpointStore;
import io.github.adityabsd.casetriage.workflow.CaseRecord;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** SQLite-backed audit_log and checkpoints tables (see schema.sql). Case state is stored as JSON. */
@Component
public class JdbcStores implements AuditLog, CheckpointStore {

    private final JdbcTemplate jdbc;
    private final ObjectMapper json;

    public JdbcStores(JdbcTemplate jdbc, ObjectMapper json) {
        this.jdbc = jdbc;
        this.json = json;
    }

    @Override
    public void append(AuditEntry e) {
        jdbc.update("INSERT INTO audit_log (case_id, step, input, output, actor, at) VALUES (?, ?, ?, ?, ?, ?)",
                e.caseId(), e.step(), e.input(), e.output(), e.actor(), e.at().toString());
    }

    @Override
    public List<AuditEntry> forCase(String caseId) {
        return jdbc.query("SELECT case_id, step, input, output, actor, at FROM audit_log WHERE case_id = ? ORDER BY id",
                (rs, i) -> new AuditEntry(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4),
                        rs.getString(5), Instant.parse(rs.getString(6))),
                caseId);
    }

    @Override
    public void save(CaseRecord record) {
        jdbc.update("""
                INSERT INTO checkpoints (case_id, status, state_json, updated_at) VALUES (?, ?, ?, ?)
                ON CONFLICT(case_id) DO UPDATE SET status = excluded.status,
                    state_json = excluded.state_json, updated_at = excluded.updated_at
                """, record.caseId(), record.status().name(), toJson(record), Instant.now().toString());
    }

    @Override
    public Optional<CaseRecord> find(String caseId) {
        return jdbc.query("SELECT state_json FROM checkpoints WHERE case_id = ?",
                (rs, i) -> fromJson(rs.getString(1)), caseId).stream().findFirst();
    }

    private String toJson(CaseRecord record) {
        try {
            return json.writeValueAsString(record);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not save case " + record.caseId(), e);
        }
    }

    private CaseRecord fromJson(String value) {
        try {
            return json.readValue(value, CaseRecord.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Could not read saved case state", e);
        }
    }
}
