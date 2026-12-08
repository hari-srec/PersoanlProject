-- Module: inventory (3.6) – FR-BR-11, AS-54, ADR-066: stock adjustment requests with approval above the thresholds.
-- unit_cost / value_at_cost are confidential (ADR-057): never returned to roles without CATALOG_COST_VIEW.

CREATE TABLE stock_adjustment
(
    id                BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id   BIGINT        NOT NULL,
    branch_id         BIGINT        NOT NULL,
    batch_id          BIGINT        NOT NULL,
    variant_id        BIGINT        NOT NULL,
    direction         VARCHAR(10)   NOT NULL,
    quantity          INT           NOT NULL,
    reason            VARCHAR(30)   NOT NULL,
    comment           VARCHAR(500)  NOT NULL,
    status            VARCHAR(10)   NOT NULL,
    requires_approval BOOLEAN       NOT NULL,
    approval_reason   VARCHAR(10)   NULL,
    unit_cost         DECIMAL(12, 2) NULL,
    value_at_cost     DECIMAL(12, 2) NULL,
    expires_at        DATETIME(6)   NULL,
    decided_by        VARCHAR(64)   NULL,
    decided_at        DATETIME(6)   NULL,
    decision_comment  VARCHAR(500)  NULL,
    applied_at        DATETIME(6)   NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_stock_adjustment PRIMARY KEY (id),
    CONSTRAINT uk_stock_adjustment_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_stock_adjustment_org_batch FOREIGN KEY (organization_id, batch_id) REFERENCES inventory_batch (organization_id, id),
    CONSTRAINT fk_stock_adjustment_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT ck_stock_adjustment_direction CHECK (REGEXP_LIKE(direction, '^(INCREASE|DECREASE)$', 'c')),
    CONSTRAINT ck_stock_adjustment_reason_direction CHECK (
        REGEXP_LIKE(reason, '^(COUNT_CORRECTION|RECEIPT_CORRECTION|OTHER)$', 'c')
            OR (REGEXP_LIKE(reason, '^FOUND_STOCK$', 'c') AND REGEXP_LIKE(direction, '^INCREASE$', 'c'))
            OR (REGEXP_LIKE(reason, '^QUALITY_HOLD$', 'c') AND REGEXP_LIKE(direction, '^DECREASE$', 'c'))),
    CONSTRAINT ck_stock_adjustment_status CHECK (REGEXP_LIKE(status, '^(APPLIED|PENDING|REJECTED|CANCELLED|EXPIRED)$', 'c')),
    CONSTRAINT ck_stock_adjustment_quantity CHECK (quantity BETWEEN 1 AND 10000),
    CONSTRAINT ck_stock_adjustment_comment CHECK (CHAR_LENGTH(TRIM(comment)) BETWEEN 3 AND 500),
    CONSTRAINT ck_stock_adjustment_approval_reason CHECK (
        (requires_approval AND REGEXP_LIKE(approval_reason, '^(QUANTITY|VALUE|NO_COST)$', 'c'))
            OR (NOT requires_approval AND approval_reason IS NULL)),
    CONSTRAINT ck_stock_adjustment_cost CHECK ((unit_cost IS NULL) = (value_at_cost IS NULL)
        AND (unit_cost IS NULL OR (unit_cost >= 0 AND value_at_cost >= 0))),
    CONSTRAINT ck_stock_adjustment_pending CHECK (NOT REGEXP_LIKE(status, '^PENDING$', 'c')
        OR (requires_approval AND expires_at IS NOT NULL)),
    CONSTRAINT ck_stock_adjustment_applied CHECK (REGEXP_LIKE(status, '^APPLIED$', 'c') = (applied_at IS NOT NULL))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_stock_adjustment_org_branch_status ON stock_adjustment (organization_id, branch_id, status, created_at);
-- Adjustment expiry job (ADR-069).
CREATE INDEX idx_stock_adjustment_status_expires ON stock_adjustment (status, expires_at);
