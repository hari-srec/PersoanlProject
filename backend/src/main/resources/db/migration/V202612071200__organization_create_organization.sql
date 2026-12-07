-- Module: organization (3.2) – FR-ADM-01, AS-02, AS-03, AS-04, NFR-34
-- A bakery business (tenant root). One in the MVP, but every query is organization-scoped (ADR-049).
-- GSTIN: format checked here; the check digit is validated by the application (Gstin value object).

CREATE TABLE organization
(
    id            BIGINT       NOT NULL AUTO_INCREMENT,
    legal_name    VARCHAR(200) NOT NULL,
    display_name  VARCHAR(150) NOT NULL,
    gstin         CHAR(15)     NOT NULL,
    state_code    CHAR(2)      NOT NULL DEFAULT '33',
    state_name    VARCHAR(50)  NOT NULL DEFAULT 'Tamil Nadu',
    address_line1 VARCHAR(150) NOT NULL,
    address_line2 VARCHAR(150) NULL,
    city          VARCHAR(80)  NOT NULL,
    pincode       CHAR(6)      NOT NULL,
    phone         VARCHAR(15)  NOT NULL,
    email         VARCHAR(254) NOT NULL,
    is_active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    DATETIME(6)  NOT NULL,
    created_by    VARCHAR(64)  NOT NULL,
    updated_at    DATETIME(6)  NOT NULL,
    updated_by    VARCHAR(64)  NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT pk_organization PRIMARY KEY (id),
    CONSTRAINT uk_organization_gstin UNIQUE (gstin),
    CONSTRAINT ck_organization_gstin_format
        CHECK (REGEXP_LIKE(gstin, '^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$', 'c')),
    CONSTRAINT ck_organization_gstin_state CHECK (LEFT(gstin, 2) = state_code),
    CONSTRAINT ck_organization_state_code CHECK (REGEXP_LIKE(state_code, '^[0-9]{2}$', 'c')),
    CONSTRAINT ck_organization_pincode CHECK (REGEXP_LIKE(pincode, '^[1-9][0-9]{5}$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
