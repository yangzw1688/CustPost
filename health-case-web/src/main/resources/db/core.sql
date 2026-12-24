-- Core tables for a fresh CustPost installation. Existing rows and constraints are never replaced.
CREATE TABLE IF NOT EXISTS service_insured (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    phone VARCHAR(20),
    id_type VARCHAR(20),
    id_no VARCHAR(50),
    gender VARCHAR(10),
    birthday DATE,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_insured_phone (phone),
    INDEX idx_insured_document (id_no)
);

CREATE TABLE IF NOT EXISTS service_policy (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    policy_no VARCHAR(64) NOT NULL UNIQUE,
    product_name VARCHAR(200) NOT NULL,
    applicant_name VARCHAR(100),
    applicant_id_type VARCHAR(30),
    applicant_id_no VARCHAR(100),
    applicant_phone VARCHAR(30),
    insured_name VARCHAR(100),
    insured_id_type VARCHAR(30),
    insured_id_no VARCHAR(100),
    insured_phone VARCHAR(30),
    premium DECIMAL(12,2) DEFAULT 0,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    start_date DATE,
    end_date DATE,
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    insurer_name VARCHAR(200),
    project_id BIGINT,
    INDEX idx_policy_project (project_id),
    INDEX idx_policy_insured (insured_name),
    INDEX idx_policy_applicant (applicant_name),
    INDEX idx_policy_insured_phone (insured_phone),
    INDEX idx_policy_applicant_phone (applicant_phone),
    INDEX idx_policy_status (status),
    INDEX idx_policy_created (create_time, id)
);

CREATE TABLE IF NOT EXISTS service_policy_operation_log (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    policy_id BIGINT NOT NULL,
    operation_type VARCHAR(50) NOT NULL,
    operation_content VARCHAR(500),
    operator VARCHAR(100),
    create_time DATETIME DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_policy_operation (policy_id, create_time),
    INDEX idx_policy_log_created (create_time, id)
);

CREATE TABLE IF NOT EXISTS service_record (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    name VARCHAR(50) NOT NULL,
    phone VARCHAR(20) NOT NULL,
    case_title VARCHAR(200) NOT NULL,
    case_description TEXT,
    visit_date DATE,
    status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    process_remark VARCHAR(1000),
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    reporter_name VARCHAR(50),
    reporter_phone VARCHAR(20),
    reporter_id_type VARCHAR(20),
    reporter_id_no VARCHAR(50),
    insured_id BIGINT,
    policy_id BIGINT,
    INDEX idx_record_phone (phone, create_time),
    INDEX idx_record_status (status),
    INDEX idx_record_created (create_time, id),
    INDEX idx_record_insured (insured_id),
    INDEX idx_record_policy (policy_id)
);

CREATE TABLE IF NOT EXISTS service_record_image (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    service_record_id BIGINT NOT NULL,
    original_name VARCHAR(255),
    file_name VARCHAR(255) NOT NULL,
    file_path VARCHAR(500) NOT NULL,
    file_url VARCHAR(500),
    sort INT NOT NULL DEFAULT 0,
    create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_record_image (service_record_id, sort, id)
);
