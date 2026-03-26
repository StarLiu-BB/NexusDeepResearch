CREATE TABLE IF NOT EXISTS research_task (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36),
    kb_id VARCHAR(36),
    topic TEXT,
    status ENUM('PENDING', 'RUNNING', 'COMPLETED', 'FAILED') NOT NULL,
    report LONGTEXT,
    created_at DATETIME,
    updated_at DATETIME,
    INDEX idx_research_task_user_id (user_id),
    INDEX idx_research_task_kb_id (kb_id)
);

CREATE TABLE IF NOT EXISTS knowledge_base (
    id VARCHAR(36) PRIMARY KEY,
    user_id VARCHAR(36),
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
    status ENUM('PROCESSING', 'READY', 'FAILED') NOT NULL,
    created_at DATETIME,
    INDEX idx_knowledge_document_kb_id (kb_id)
);
