CREATE TABLE IF NOT EXISTS settlement_batch (
    batch_no VARCHAR(40) PRIMARY KEY,
    insurer_id BIGINT NOT NULL,
    insurer_name VARCHAR(200) NOT NULL,
    project_id BIGINT,
    project_name VARCHAR(200),
    date_from DATE NOT NULL,
    date_to DATE NOT NULL,
    system_count INT NOT NULL,
    system_total DECIMAL(18,2) NOT NULL,
    partner_count INT,
    partner_total DECIMAL(18,2),
    matched_count INT,
    difference_count INT NOT NULL DEFAULT 0,
    pending_count INT NOT NULL DEFAULT 0,
    round_no INT NOT NULL DEFAULT 0,
    revision INT NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL,
    created_by VARCHAR(32) NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_settlement_date (created_at, batch_no)
);

CREATE TABLE IF NOT EXISTS settlement_item (
    batch_no VARCHAR(40) NOT NULL,
    case_id BIGINT NOT NULL,
    active_case BIGINT UNIQUE,
    policy_no VARCHAR(200),
    project_id BIGINT NOT NULL,
    project_code VARCHAR(128),
    project_name VARCHAR(200),
    insurer_code VARCHAR(128),
    payout_amount DECIMAL(12,2) NOT NULL,
    payment_confirmed_at DATETIME NOT NULL,
    PRIMARY KEY(batch_no,case_id),
    INDEX idx_settlement_project (batch_no,project_id)
);

CREATE TABLE IF NOT EXISTS settlement_difference (
    batch_no VARCHAR(40) NOT NULL,
    round_no INT NOT NULL,
    case_id BIGINT NOT NULL,
    difference_type VARCHAR(32) NOT NULL,
    system_amount DECIMAL(12,2),
    partner_amount DECIMAL(12,2),
    resolution VARCHAR(500),
    resolved_by VARCHAR(32),
    resolved_at DATETIME,
    PRIMARY KEY(batch_no,round_no,case_id)
);

CREATE TABLE IF NOT EXISTS settlement_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_no VARCHAR(40) NOT NULL,
    action_name VARCHAR(24) NOT NULL,
    actor VARCHAR(32) NOT NULL,
    remark VARCHAR(600),
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_settlement_event (batch_no,id)
);
