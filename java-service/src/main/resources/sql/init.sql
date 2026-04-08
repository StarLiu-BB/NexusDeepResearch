CREATE TABLE IF NOT EXISTS research_task (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(64),
    kb_id VARCHAR(36),
    topic TEXT,
    status VARCHAR(32) NOT NULL,
    phase VARCHAR(32) NOT NULL,
    progress INT NOT NULL DEFAULT 0,
    trace_id VARCHAR(64),
    error_code VARCHAR(64),
    error_message TEXT,
    retry_count INT NOT NULL DEFAULT 0,
    report_id VARCHAR(36),
    report LONGTEXT,
    cancel_requested BOOLEAN NOT NULL DEFAULT FALSE,
    created_at DATETIME,
    updated_at DATETIME,
    started_at DATETIME,
    completed_at DATETIME,
    INDEX idx_research_task_user_id (user_id),
    INDEX idx_research_task_kb_id (kb_id)
);

ALTER TABLE research_task ADD COLUMN IF NOT EXISTS phase VARCHAR(32) NOT NULL DEFAULT 'PENDING';
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS progress INT NOT NULL DEFAULT 0;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS trace_id VARCHAR(64) NULL;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS error_code VARCHAR(64) NULL;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS error_message TEXT NULL;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS retry_count INT NOT NULL DEFAULT 0;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS report_id VARCHAR(36) NULL;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS cancel_requested BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS started_at DATETIME NULL;
ALTER TABLE research_task ADD COLUMN IF NOT EXISTS completed_at DATETIME NULL;

CREATE TABLE IF NOT EXISTS knowledge_base (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(64),
    name VARCHAR(255),
    created_at DATETIME,
    INDEX idx_knowledge_base_user_id (user_id)
);

CREATE TABLE IF NOT EXISTS knowledge_document (
    id VARCHAR(36) PRIMARY KEY,
    kb_id VARCHAR(36),
    filename VARCHAR(255),
    file_hash VARCHAR(64) UNIQUE,
    chunk_count INT,
    status VARCHAR(20) NOT NULL,
    source_type VARCHAR(32),
    source_url VARCHAR(512),
    storage_path VARCHAR(1024),
    file_size BIGINT,
    page_count INT,
    index_version BIGINT,
    error_message TEXT,
    created_at DATETIME,
    updated_at DATETIME,
    last_indexed_at DATETIME,
    INDEX idx_knowledge_document_kb_id (kb_id)
);

ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS source_type VARCHAR(32) NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS source_url VARCHAR(512) NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS storage_path VARCHAR(1024) NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS file_size BIGINT NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS page_count INT NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS index_version BIGINT NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS error_message TEXT NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS updated_at DATETIME NULL;
ALTER TABLE knowledge_document ADD COLUMN IF NOT EXISTS last_indexed_at DATETIME NULL;

CREATE TABLE IF NOT EXISTS task_event (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    task_id VARCHAR(36) NOT NULL,
    event_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    phase VARCHAR(32) NOT NULL,
    progress INT NOT NULL,
    message TEXT,
    trace_id VARCHAR(64),
    payload_json LONGTEXT,
    created_at DATETIME NOT NULL,
    INDEX idx_task_event_task_id (task_id),
    INDEX idx_task_event_trace_id (trace_id)
);

CREATE TABLE IF NOT EXISTS research_report (
    id VARCHAR(36) PRIMARY KEY,
    task_id VARCHAR(36) NOT NULL,
    title VARCHAR(255),
    summary TEXT,
    markdown LONGTEXT,
    confidence_note TEXT,
    created_at DATETIME NOT NULL,
    INDEX idx_research_report_task_id (task_id)
);

CREATE TABLE IF NOT EXISTS report_citation (
    id VARCHAR(36) PRIMARY KEY,
    report_id VARCHAR(36) NOT NULL,
    task_id VARCHAR(36) NOT NULL,
    section_name VARCHAR(128),
    claim_text TEXT,
    source_type VARCHAR(32),
    source_title VARCHAR(255),
    file_name VARCHAR(255),
    page_number INT,
    source_url VARCHAR(512),
    snippet TEXT,
    confidence DOUBLE,
    created_at DATETIME NOT NULL,
    INDEX idx_report_citation_report_id (report_id),
    INDEX idx_report_citation_task_id (task_id)
);

CREATE TABLE IF NOT EXISTS user_account (
    id VARCHAR(36) PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    display_name VARCHAR(128) NOT NULL,
    password_hash VARCHAR(128) NOT NULL,
    role VARCHAR(20) NOT NULL,
    created_at DATETIME NOT NULL,
    last_login_at DATETIME NULL,
    INDEX idx_user_account_username (username)
);
