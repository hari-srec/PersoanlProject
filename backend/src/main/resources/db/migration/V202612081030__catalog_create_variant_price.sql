-- Module: catalog (3.3) – GST-inclusive selling price history (FR-ADM-06, OQ-01, ADR-014; never changed by discounts).
-- branch_id is reserved for branch overrides (OQ-07, post-MVP, ADR-061) and must stay NULL until then.
-- Half-open UTC periods [effective_from, effective_to), contiguous per variant (ADR-056).

CREATE TABLE variant_price
(
    id              BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id BIGINT        NOT NULL,
    variant_id      BIGINT        NOT NULL,
    branch_id       BIGINT        NULL,
    amount          DECIMAL(12, 2) NOT NULL,
    effective_from  DATETIME(6)   NOT NULL,
    effective_to    DATETIME(6)   NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_variant_price PRIMARY KEY (id),
    CONSTRAINT uk_variant_price_variant_id_effective_from UNIQUE (variant_id, effective_from),
    CONSTRAINT fk_variant_price_org_variant FOREIGN KEY (organization_id, variant_id) REFERENCES product_variant (organization_id, id),
    CONSTRAINT ck_variant_price_amount CHECK (amount > 0),
    CONSTRAINT ck_variant_price_no_branch_override CHECK (branch_id IS NULL),
    CONSTRAINT ck_variant_price_period CHECK (effective_to IS NULL OR effective_to > effective_from)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_variant_price_org_variant ON variant_price (organization_id, variant_id);
