-- Module: catalog (3.3) – standard unit cost history (FR-ADM-08, AS-25); confidential (ADR-057).
-- Half-open UTC periods [effective_from, effective_to), contiguous per variant (ADR-056).

CREATE TABLE variant_cost
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id BIGINT        NOT NULL,
    variant_id      BIGINT        NOT NULL,
    amount          DECIMAL(12, 2) NOT NULL,
    effective_from  DATETIME(6)   NOT NULL,
    effective_to    DATETIME(6)   NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_variant_cost PRIMARY KEY (id),
    CONSTRAINT uk_variant_cost_variant_id_effective_from UNIQUE (variant_id, effective_from),
    CONSTRAINT fk_variant_cost_org_variant FOREIGN KEY (organization_id, variant_id) REFERENCES product_variant (organization_id, id),
    CONSTRAINT ck_variant_cost_amount CHECK (amount >= 0),
    CONSTRAINT ck_variant_cost_period CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_variant_cost_org_variant ON variant_cost (organization_id, variant_id);
