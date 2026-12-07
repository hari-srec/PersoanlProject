-- Module: auth (3.1) – FR-ADM-13, NFR-13, NFR-19, ADR-035, ADR-039, ADR-040
-- Staff accounts. organization_id gets its foreign key in module 3.2 (organization table); NULL only for SUPER_ADMIN.
-- Usernames are stored lower case (check constraint); the case-insensitive collation makes the unique key
-- case-insensitive as well.
-- Login bookkeeping (failed_login_count, last_failed_login_at, locked_until, last_login_at) is written by targeted
-- UPDATE statements that do not touch version/updated_* (ADR-040).

CREATE TABLE staff_user
(
    id                          BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id             BIGINT       NULL,
    role_id                     BIGINT       NOT NULL,
    username                    VARCHAR(50)  NOT NULL,
    full_name                   VARCHAR(150) NOT NULL,
    email                       VARCHAR(254) NULL,
    password_hash               VARCHAR(100) NOT NULL,
    password_changed_at         DATETIME(6)  NOT NULL,
    is_password_change_required BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active                   BOOLEAN      NOT NULL DEFAULT TRUE,
    failed_login_count          INT          NOT NULL DEFAULT 0,
    last_failed_login_at        DATETIME(6)  NULL,
    locked_until                DATETIME(6)  NULL,
    last_login_at               DATETIME(6)  NULL,
    created_at                  DATETIME(6)  NOT NULL,
    created_by                  VARCHAR(64)  NOT NULL,
    updated_at                  DATETIME(6)  NOT NULL,
    updated_by                  VARCHAR(64)  NOT NULL,
    version                     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_staff_user PRIMARY KEY (id),
    CONSTRAINT uk_staff_user_username UNIQUE (username),
    CONSTRAINT uk_staff_user_email UNIQUE (email),
    CONSTRAINT fk_staff_user_role_id FOREIGN KEY (role_id) REFERENCES role (id),
    CONSTRAINT ck_staff_user_username_format CHECK (REGEXP_LIKE(username, '^[a-z0-9][a-z0-9._-]{2,49}$', 'c')),
    CONSTRAINT ck_staff_user_failed_login_count_non_negative CHECK (failed_login_count >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_staff_user_role_id ON staff_user (role_id);
CREATE INDEX idx_staff_user_organization_id ON staff_user (organization_id);
