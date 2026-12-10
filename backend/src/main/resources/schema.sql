DROP TABLE IF EXISTS rule_execution_log;
DROP TABLE IF EXISTS rule_published;
DROP TABLE IF EXISTS rule_def;

CREATE TABLE rule_def (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_code VARCHAR(64) NOT NULL UNIQUE,
    rule_name VARCHAR(128) NOT NULL,
    scene_code VARCHAR(64) NOT NULL,
    description VARCHAR(500),
    priority INT NOT NULL DEFAULT 100,
    terminate_on_hit BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    version INT NOT NULL DEFAULT 1,
    root_json CLOB NOT NULL,
    actions_json CLOB NOT NULL,
    gray_ratio INT NOT NULL DEFAULT 100,
    stable_version INT,
    published_version INT,
    updated_by VARCHAR(64),
    update_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_rule_scene_priority ON rule_def(scene_code, priority, rule_code);

CREATE TABLE rule_published (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    rule_id BIGINT NOT NULL,
    version INT NOT NULL,
    root_json CLOB NOT NULL,
    actions_json CLOB NOT NULL,
    published_by VARCHAR(64),
    published_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(rule_id, version),
    FOREIGN KEY (rule_id) REFERENCES rule_def(id) ON DELETE CASCADE
);

CREATE TABLE rule_execution_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    biz_no VARCHAR(80) NOT NULL,
    scene_code VARCHAR(64) NOT NULL,
    hit BOOLEAN NOT NULL,
    cost_ms BIGINT NOT NULL,
    result_json CLOB NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_execution_created ON rule_execution_log(created_at DESC);
CREATE INDEX idx_execution_biz ON rule_execution_log(biz_no);
