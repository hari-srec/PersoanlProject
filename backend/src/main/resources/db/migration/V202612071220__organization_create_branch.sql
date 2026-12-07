-- Module: organization (3.2) – FR-ADM-02, ADR-010, ADR-045
-- Branch code: three capital letters, unique per organization including deactivated branches (never reused),
-- immutable (enforced by the application: no API changes it). (organization_id, id) is unique so other tables can
-- reference a branch together with its organization (composite foreign keys, ADR-049).

CREATE TABLE branch
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id BIGINT       NOT NULL,
    code            CHAR(3)      NOT NULL,
    name            VARCHAR(100) NOT NULL,
    address_line1   VARCHAR(150) NOT NULL,
    address_line2   VARCHAR(150) NULL,
    city            VARCHAR(80)  NOT NULL,
    pincode         CHAR(6)      NOT NULL,
    phone           VARCHAR(15)  NOT NULL,
    has_pickup      BOOLEAN      NOT NULL DEFAULT TRUE,
    has_delivery    BOOLEAN      NOT NULL DEFAULT FALSE,
    is_active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      DATETIME(6)  NOT NULL,
    created_by      VARCHAR(64)  NOT NULL,
    updated_at      DATETIME(6)  NOT NULL,
    updated_by      VARCHAR(64)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_branch PRIMARY KEY (id),
    CONSTRAINT uk_branch_organization_id_code UNIQUE (organization_id, code),
    CONSTRAINT uk_branch_organization_id_name UNIQUE (organization_id, name),
    CONSTRAINT uk_branch_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_branch_organization_id FOREIGN KEY (organization_id) REFERENCES organization (id),
    CONSTRAINT ck_branch_code_format CHECK (REGEXP_LIKE(code, '^[A-Z]{3}$', 'c')),
    CONSTRAINT ck_branch_pincode CHECK (REGEXP_LIKE(pincode, '^[1-9][0-9]{5}$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
