CREATE TABLE IF NOT EXISTS partner_policy_source (
    company_id BIGINT NOT NULL,
    external_policy_id VARCHAR(64) NOT NULL,
    policy_id BIGINT NOT NULL UNIQUE,
    applicant_reference VARCHAR(64),
    insured_reference VARCHAR(64),
    request_fingerprint VARCHAR(43) NOT NULL,
    received_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (company_id, external_policy_id),
    INDEX idx_partner_policy_applicant (company_id, applicant_reference),
    INDEX idx_partner_policy_insured (company_id, insured_reference)
);

CREATE TABLE IF NOT EXISTS partner_customer_binding (
    company_id BIGINT NOT NULL,
    customer_reference VARCHAR(64) NOT NULL,
    phone VARCHAR(11) NOT NULL,
    bound_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (company_id, customer_reference)
);
