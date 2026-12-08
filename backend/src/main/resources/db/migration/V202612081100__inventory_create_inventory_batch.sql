-- Module: inventory (3.4) – BR-01 – BR-03, BR-13, ADR-002, ADR-062: stock per batch of one branch and variant.
-- Quantities are whole units (AS-39). The CHECKs keep every quantity >= 0 (adjusted is a signed net) and the
-- quantity identity received + adjusted = available + reserved + sold + wasted + transferred_out.

CREATE TABLE inventory_batch
(
    id                  BIGINT      NOT NULL AUTO_INCREMENT,
    organization_id     BIGINT      NOT NULL,
    branch_id           BIGINT      NOT NULL,
    variant_id          BIGINT      NOT NULL,
    batch_number        VARCHAR(16) NOT NULL,
    source              VARCHAR(20) NOT NULL,
    supplier_lot        VARCHAR(60) NULL,
    manufactured_at     DATETIME(6) NOT NULL,
    expires_at          DATETIME(6) NOT NULL,
    qty_received        INT         NOT NULL,
    qty_available       INT         NOT NULL,
    qty_reserved        INT         NOT NULL DEFAULT 0,
    qty_sold            INT         NOT NULL DEFAULT 0,
    qty_wasted          INT         NOT NULL DEFAULT 0,
    qty_adjusted        INT         NOT NULL DEFAULT 0,
    qty_transferred_out INT         NOT NULL DEFAULT 0,
    status              VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_inventory_batch PRIMARY KEY (id),
    CONSTRAINT uk_inventory_batch_branch_id_batch_number UNIQUE (branch_id, batch_number),
    CONSTRAINT uk_inventory_batch_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_inventory_batch_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT fk_inventory_batch_org_variant FOREIGN KEY (organization_id, variant_id) REFERENCES product_variant (organization_id, id),
    CONSTRAINT ck_inventory_batch_number_format CHECK (REGEXP_LIKE(batch_number, '^[A-Z]{3}-[0-9]{6}-[0-9]{4}$', 'c')),
    CONSTRAINT ck_inventory_batch_source CHECK (REGEXP_LIKE(source, '^(RECEIPT|PRODUCTION|TRANSFER_IN)$', 'c')),
    CONSTRAINT ck_inventory_batch_status CHECK (REGEXP_LIKE(status, '^(ACTIVE|DEPLETED|EXPIRED|BLOCKED)$', 'c')),
    CONSTRAINT ck_inventory_batch_supplier_lot CHECK (supplier_lot IS NULL
        OR REGEXP_LIKE(supplier_lot, '^[A-Za-z0-9][A-Za-z0-9 ./_-]{0,59}$', 'c')),
    CONSTRAINT ck_inventory_batch_dates CHECK (expires_at > manufactured_at),
    CONSTRAINT ck_inventory_batch_quantities CHECK (qty_received > 0 AND qty_available >= 0 AND qty_reserved >= 0
        AND qty_sold >= 0 AND qty_wasted >= 0 AND qty_transferred_out >= 0),
    CONSTRAINT ck_inventory_batch_identity CHECK (qty_received + qty_adjusted
        = qty_available + qty_reserved + qty_sold + qty_wasted + qty_transferred_out),
    CONSTRAINT ck_inventory_batch_depleted_empty CHECK (NOT REGEXP_LIKE(status, '^DEPLETED$', 'c')
        OR (qty_available = 0 AND qty_reserved = 0))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- FEFO allocation (ADR-064): lock a variant's batches at a branch in expiry order.
CREATE INDEX idx_inventory_batch_fefo ON inventory_batch (organization_id, branch_id, variant_id, expires_at);
-- Expiring-soon list of a branch.
CREATE INDEX idx_inventory_batch_expiry ON inventory_batch (organization_id, branch_id, expires_at);
