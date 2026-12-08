-- Module: catalog (3.3) – ADR-006, ADR-056: GST rate history per HSN code as half-open IST date periods
-- [effective_from, effective_to). Overlaps are prevented by the service (HSN row lock); the unique start and the
-- period check are database backstops.

CREATE TABLE gst_rate
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id BIGINT        NOT NULL,
    hsn_code_id     BIGINT        NOT NULL,
    rate            DECIMAL(5, 2) NOT NULL,
    effective_from  DATE          NOT NULL,
    effective_to    DATE          NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_gst_rate PRIMARY KEY (id),
    CONSTRAINT uk_gst_rate_hsn_code_id_effective_from UNIQUE (hsn_code_id, effective_from),
    CONSTRAINT fk_gst_rate_org_hsn_code FOREIGN KEY (organization_id, hsn_code_id) REFERENCES hsn_code (organization_id, id),
    CONSTRAINT ck_gst_rate_rate CHECK (rate >= 0 AND rate < 100),
    CONSTRAINT ck_gst_rate_period CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_gst_rate_org_hsn_code ON gst_rate (organization_id, hsn_code_id);
