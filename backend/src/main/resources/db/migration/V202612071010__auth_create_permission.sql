-- Module: auth (3.1) – AS-22, ADR-036
-- Reference table: permission codes <MODULE>_<RESOURCE>_<ACTION>. Each module seeds its own rows.

CREATE TABLE permission
(
    id          BIGINT       NOT NULL AUTO_INCREMENT,
    code        VARCHAR(60)  NOT NULL,
    module      VARCHAR(30)  NOT NULL,
    description VARCHAR(200) NOT NULL,
    created_at  DATETIME(6)  NOT NULL,
    created_by  VARCHAR(64)  NOT NULL,
    CONSTRAINT pk_permission PRIMARY KEY (id),
    CONSTRAINT uk_permission_code UNIQUE (code),
    CONSTRAINT ck_permission_code_format CHECK (REGEXP_LIKE(code, '^[A-Z][A-Z0-9_]*$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
