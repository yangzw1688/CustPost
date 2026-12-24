CREATE TABLE IF NOT EXISTS case_event (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    case_id BIGINT NOT NULL,
    event_type VARCHAR(24) NOT NULL,
    previous_status VARCHAR(20),
    next_status VARCHAR(20),
    actor VARCHAR(32) NOT NULL,
    remark VARCHAR(500),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_case_event (case_id, event_type, id)
);
