-- Module: inventory (3.6) – FR-BR-13, BR-05, ADR-067: one row per expired batch written off. Insert-only; the
-- EXPIRY_WRITE_OFF ledger row references it, and wastage reporting (3.13) attaches reasons and costs to it.

CREATE TABLE expiry_write_off
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    organization_id BIGINT      NOT NULL,
    branch_id       BIGINT      NOT NULL,
    batch_id        BIGINT      NOT NULL,
    variant_id      BIGINT      NOT NULL,
    quantity        INT         NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    created_by      VARCHAR(64) NOT NULL,
    actor_role      VARCHAR(30) NULL,
    CONSTRAINT pk_expiry_write_off PRIMARY KEY (id),
    CONSTRAINT uk_expiry_write_off_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_expiry_write_off_org_batch FOREIGN KEY (organization_id, batch_id) REFERENCES inventory_batch (organization_id, id),
    CONSTRAINT fk_expiry_write_off_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT ck_expiry_write_off_quantity CHECK (quantity > 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_expiry_write_off_org_branch_time ON expiry_write_off (organization_id, branch_id, created_at);
