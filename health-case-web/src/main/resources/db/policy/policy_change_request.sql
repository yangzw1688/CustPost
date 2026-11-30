CREATE TABLE IF NOT EXISTS policy_change_request (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    policy_id BIGINT NOT NULL,
    policy_no VARCHAR(120) NOT NULL,
    before_json TEXT NOT NULL,
    after_json TEXT NOT NULL,
    reason VARCHAR(200) NOT NULL,
    status VARCHAR(12) NOT NULL,
    submitted_by VARCHAR(20) NOT NULL,
    submitted_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_by VARCHAR(20),
    reviewed_at DATETIME,
    review_remark VARCHAR(200),
    INDEX idx_policy_change_status (status, id),
    INDEX idx_policy_change_policy (policy_id, status),
    INDEX idx_policy_change_submitter (submitted_by, id)
);
