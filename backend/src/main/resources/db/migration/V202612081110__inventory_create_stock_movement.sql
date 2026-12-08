-- Module: inventory (3.4) – BR-08, ADR-015, ADR-063: the append-only stock movement ledger. One row per batch per
-- quantity change, written in the same transaction as the batch update. Rows are never updated or deleted (NFR-30).
-- Every row carries the signed delta of each batch quantity column; the identity CHECK holds per row.

CREATE TABLE stock_movement
(
    id                    BIGINT      NOT NULL AUTO_INCREMENT,
    organization_id       BIGINT      NOT NULL,
    branch_id             BIGINT      NOT NULL,
    variant_id            BIGINT      NOT NULL,
    batch_id              BIGINT      NOT NULL,
    movement_type         VARCHAR(30) NOT NULL,
    quantity              INT         NOT NULL,
    received_delta        INT         NOT NULL DEFAULT 0,
    available_delta       INT         NOT NULL DEFAULT 0,
    reserved_delta        INT         NOT NULL DEFAULT 0,
    sold_delta            INT         NOT NULL DEFAULT 0,
    wasted_delta          INT         NOT NULL DEFAULT 0,
    adjusted_delta        INT         NOT NULL DEFAULT 0,
    transferred_out_delta INT         NOT NULL DEFAULT 0,
    available_after       INT         NOT NULL,
    reserved_after        INT         NOT NULL,
    reference_type        VARCHAR(30) NOT NULL,
    reference_id          VARCHAR(64) NOT NULL,
    correlation_id        VARCHAR(64) NULL,
    created_at            DATETIME(6) NOT NULL,
    created_by            VARCHAR(64) NOT NULL,
    actor_role            VARCHAR(30) NULL,
    CONSTRAINT pk_stock_movement PRIMARY KEY (id),
    CONSTRAINT fk_stock_movement_org_batch FOREIGN KEY (organization_id, batch_id) REFERENCES inventory_batch (organization_id, id),
    CONSTRAINT fk_stock_movement_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT ck_stock_movement_type CHECK (REGEXP_LIKE(movement_type,
        '^(RECEIPT_IN|PRODUCTION_IN|TRANSFER_IN|RESERVE|RESERVATION_RELEASE|SALE_OUT|RESERVED_SALE_OUT|ADJUSTMENT_IN|ADJUSTMENT_OUT|WASTAGE_OUT|EXPIRY_WRITE_OFF|TRANSFER_OUT)$',
        'c')),
    CONSTRAINT ck_stock_movement_quantity CHECK (quantity > 0),
    CONSTRAINT ck_stock_movement_identity CHECK (received_delta + adjusted_delta
        = available_delta + reserved_delta + sold_delta + wasted_delta + transferred_out_delta),
    CONSTRAINT ck_stock_movement_after CHECK (available_after >= 0 AND reserved_after >= 0),
    CONSTRAINT ck_stock_movement_reference_type CHECK (REGEXP_LIKE(reference_type, '^[A-Z][A-Z_]{1,29}$', 'c')),
    CONSTRAINT ck_stock_movement_reference_id CHECK (CHAR_LENGTH(reference_id) BETWEEN 1 AND 64),
    CONSTRAINT ck_stock_movement_created_by CHECK (REGEXP_LIKE(created_by,
        '^(SYSTEM|ANONYMOUS|STAFF:[1-9][0-9]*|CUSTOMER:[1-9][0-9]*)$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_stock_movement_batch ON stock_movement (batch_id, id);
CREATE INDEX idx_stock_movement_org_branch_time ON stock_movement (organization_id, branch_id, created_at);
CREATE INDEX idx_stock_movement_org_branch_variant_time ON stock_movement (organization_id, branch_id, variant_id, created_at);
CREATE INDEX idx_stock_movement_reference ON stock_movement (organization_id, reference_type, reference_id);
