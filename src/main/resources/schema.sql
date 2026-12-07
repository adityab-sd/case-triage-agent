-- MySQL 8. Runs on every start; IF NOT EXISTS makes it safe to repeat.
CREATE TABLE IF NOT EXISTS audit_log (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    case_id    VARCHAR(64)  NOT NULL,
    step       VARCHAR(32)  NOT NULL,
    input      TEXT,                   -- redacted, raw case text is never stored
    output     TEXT,
    actor      VARCHAR(128) NOT NULL,  -- "agent" or the human approver id
    created_at VARCHAR(40)  NOT NULL,
    INDEX audit_log_case (case_id)
);

CREATE TABLE IF NOT EXISTS checkpoints (
    case_id    VARCHAR(64) PRIMARY KEY,
    status     VARCHAR(32) NOT NULL,
    state_json MEDIUMTEXT  NOT NULL,
    updated_at VARCHAR(40) NOT NULL
);
