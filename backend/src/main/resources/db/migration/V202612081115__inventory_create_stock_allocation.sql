-- Module: inventory (3.5) – BR-04, BR-09, BR-10, ADR-065: one allocation (COUNTER sale) or reservation (ONLINE)
-- per caller reference. The unique reference makes InventoryApi.allocate idempotent (ADR-011 at module level).

CREATE TABLE stock_allocation
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    organization_id BIGINT      NOT NULL,
    branch_id       BIGINT      NOT NULL,
    purpose         VARCHAR(10) NOT NULL,
    reference_type  VARCHAR(30) NOT NULL,
    reference_id    VARCHAR(64) NOT NULL,
    request_hash    CHAR(64)    NOT NULL,
    status          VARCHAR(10) NOT NULL,
    expires_at      DATETIME(6) NULL,
    release_reason  VARCHAR(20) NULL,
    closed_at       DATETIME(6) NULL,
    created_at DATETIME(6) NOT NULL,
    created_by VARCHAR(64) NOT NULL,
    updated_at DATETIME(6) NOT NULL,
    updated_by VARCHAR(64) NOT NULL,
    version    BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT pk_stock_allocation PRIMARY KEY (id),
    CONSTRAINT uk_stock_allocation_reference UNIQUE (organization_id, reference_type, reference_id),
    CONSTRAINT uk_stock_allocation_organization_id_id UNIQUE (organization_id, id),
    CONSTRAINT fk_stock_allocation_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT ck_stock_allocation_purpose_status CHECK (
        (REGEXP_LIKE(purpose, '^COUNTER$', 'c') AND REGEXP_LIKE(status, '^SOLD$', 'c') AND expires_at IS NULL)
            OR (REGEXP_LIKE(purpose, '^ONLINE$', 'c') AND REGEXP_LIKE(status, '^(RESERVED|RELEASED|CONSUMED)$', 'c')
            AND expires_at IS NOT NULL)),
    CONSTRAINT ck_stock_allocation_release_reason CHECK (
        (REGEXP_LIKE(status, '^RELEASED$', 'c')
            AND REGEXP_LIKE(release_reason, '^(CANCELLED|PAYMENT_FAILED|EXPIRED|NO_SHOW|OTHER)$', 'c'))
            OR (NOT REGEXP_LIKE(status, '^RELEASED$', 'c') AND release_reason IS NULL)),
    CONSTRAINT ck_stock_allocation_closed CHECK (REGEXP_LIKE(status, '^(RELEASED|CONSUMED)$', 'c') = (closed_at IS NOT NULL)),
    CONSTRAINT ck_stock_allocation_reference_type CHECK (REGEXP_LIKE(reference_type, '^[A-Z][A-Z_]{1,29}$', 'c')),
    CONSTRAINT ck_stock_allocation_hash CHECK (REGEXP_LIKE(request_hash, '^[0-9a-f]{64}$', 'c'))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

-- Reservation expiry job (NFR-07).
CREATE INDEX idx_stock_allocation_status_expires ON stock_allocation (status, expires_at);
