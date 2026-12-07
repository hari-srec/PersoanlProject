-- Module: auth (3.1) – AS-22, ADR-036
-- Reference table: fixed staff roles. Seeded and changed only by Flyway migrations.
-- REGEXP_LIKE(..., 'c') is case-sensitive; plain REGEXP follows the case-insensitive column collation.

CREATE TABLE role
(
    id            BIGINT      NOT NULL AUTO_INCREMENT,
    code          VARCHAR(30) NOT NULL,
    name          VARCHAR(60) NOT NULL,
    scope         VARCHAR(20) NOT NULL,
    display_order INT         NOT NULL,
    created_at    DATETIME(6) NOT NULL,
    created_by    VARCHAR(64) NOT NULL,
    CONSTRAINT pk_role PRIMARY KEY (id),
    CONSTRAINT uk_role_code UNIQUE (code),
    CONSTRAINT ck_role_code_format CHECK (REGEXP_LIKE(code, '^[A-Z][A-Z0-9_]*$', 'c')),
    CONSTRAINT ck_role_scope CHECK (scope IN ('SYSTEM', 'ORGANIZATION', 'BRANCH'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
