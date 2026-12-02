CREATE TABLE IF NOT EXISTS audit_log (
    id      INTEGER PRIMARY KEY AUTOINCREMENT,
    case_id TEXT NOT NULL,
    step    TEXT NOT NULL,
    input   TEXT,          -- redacted; raw case text is never stored
    output  TEXT,
    actor   TEXT NOT NULL, -- "agent" or the human approver id
    at      TEXT NOT NULL
);
CREATE INDEX IF NOT EXISTS audit_log_case ON audit_log (case_id);

CREATE TABLE IF NOT EXISTS checkpoints (
    case_id    TEXT PRIMARY KEY,
    status     TEXT NOT NULL,
    state_json TEXT NOT NULL,
    updated_at TEXT NOT NULL
);
