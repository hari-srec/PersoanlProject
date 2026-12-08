-- Module: catalog (3.3) – FR-BR-01, FR-BR-02, ADR-058: which variants a branch sells (POS / online) and its
-- low-stock threshold. Composite foreign keys keep branch and variant in the same organization (ADR-049).

CREATE TABLE branch_variant_availability
(
    id                  BIGINT  NOT NULL AUTO_INCREMENT,
    organization_id     BIGINT  NOT NULL,
    branch_id           BIGINT  NOT NULL,
    variant_id          BIGINT  NOT NULL,
    available_pos       BOOLEAN NOT NULL DEFAULT FALSE,
    available_online    BOOLEAN NOT NULL DEFAULT FALSE,
    low_stock_threshold INT     NOT NULL DEFAULT 0,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_branch_variant_availability PRIMARY KEY (id),
    CONSTRAINT uk_branch_variant_availability_branch_id_variant_id UNIQUE (branch_id, variant_id),
    CONSTRAINT fk_branch_variant_availability_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT fk_branch_variant_availability_org_variant FOREIGN KEY (organization_id, variant_id) REFERENCES product_variant (organization_id, id),
    CONSTRAINT ck_branch_variant_availability_threshold CHECK (low_stock_threshold BETWEEN 0 AND 100000)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_branch_variant_availability_org_branch ON branch_variant_availability (organization_id, branch_id);
CREATE INDEX idx_branch_variant_availability_org_variant ON branch_variant_availability (organization_id, variant_id);
