-- Module: audit (Phase 2) – BR-15, NFR-29, NFR-30
-- Append-only record of important business changes. Rows are never updated or deleted.
-- Standard append-only columns per coding-conventions §4.2: id, created_at, created_by.
-- created_by holds the actor key: 'SYSTEM' (until module 3.1), later 'STAFF:<id>' or 'CUSTOMER:<id>'.
-- organization_id / branch_id get foreign keys when those tables exist (module 3.2).

CREATE TABLE audit_log
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id BIGINT       NULL,
    branch_id       BIGINT       NULL,
    action          VARCHAR(60)  NOT NULL,
    entity_type     VARCHAR(60)  NOT NULL,
    entity_id       VARCHAR(64)  NULL,
    summary         VARCHAR(500) NULL,
    before_state    JSON         NULL,
    after_state     JSON         NULL,
    correlation_id  VARCHAR(64)  NULL,
    created_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NOT NULL,
    CONSTRAINT pk_audit_log PRIMARY KEY (id),
    CONSTRAINT ck_audit_log_action_format CHECK (action REGEXP '^[A-Z][A-Z0-9_]*$'),
    CONSTRAINT ck_audit_log_entity_type_format CHECK (entity_type REGEXP '^[A-Z][A-Z0-9_]*$')
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_audit_log_entity_type_entity_id ON audit_log (entity_type, entity_id);
CREATE INDEX idx_audit_log_organization_id_created_at ON audit_log (organization_id, created_at);
CREATE INDEX idx_audit_log_branch_id_created_at ON audit_log (branch_id, created_at);
CREATE INDEX idx_audit_log_created_by_created_at ON audit_log (created_by, created_at);
