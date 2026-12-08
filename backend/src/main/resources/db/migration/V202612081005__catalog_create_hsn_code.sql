-- Module: catalog (3.3) – FR-ADM-06, ADR-006, AS-05: HSN codes configured by the organization (codes are immutable).

CREATE TABLE hsn_code
(
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    organization_id BIGINT       NOT NULL,
    code            VARCHAR(8)   NOT NULL,
    description     VARCHAR(200) NOT NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_hsn_code PRIMARY KEY (id),
    CONSTRAINT uk_hsn_code_organization_id_code UNIQUE (organization_id, code),
    CONSTRAINT uk_hsn_code_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_hsn_code_organization_id FOREIGN KEY (organization_id) REFERENCES organization (id),
    CONSTRAINT ck_hsn_code_code_format CHECK (REGEXP_LIKE(code, '^([0-9]{4}|[0-9]{6}|[0-9]{8})$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
