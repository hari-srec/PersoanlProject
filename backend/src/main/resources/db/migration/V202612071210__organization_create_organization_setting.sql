-- Module: organization (3.2) – FR-ADM-16, ADR-044
-- Exactly one row per organization with typed, validated settings used by later modules.
-- Enum check uses REGEXP_LIKE(..., 'c'): IN (...) would be case-insensitive under utf8mb4_0900_ai_ci.

CREATE TABLE organization_setting
(
    id                                  BIGINT        NOT NULL AUTO_INCREMENT,
    organization_id                     BIGINT        NOT NULL,
    adjustment_approval_qty_threshold   INT           NOT NULL DEFAULT 5,
    adjustment_approval_value_threshold DECIMAL(12, 2) NOT NULL DEFAULT 500.00,
    checkout_reservation_minutes        INT           NOT NULL DEFAULT 15,
    online_sale_cutoff_minutes          INT           NOT NULL DEFAULT 120,
    no_show_refund_policy               VARCHAR(30)   NOT NULL DEFAULT 'FULL_REFUND',
    no_show_refund_percent              DECIMAL(5, 2) NULL,
    created_at                          DATETIME(6)   NOT NULL,
    created_by                          VARCHAR(64)   NOT NULL,
    updated_at                          DATETIME(6)   NOT NULL,
    updated_by                          VARCHAR(64)   NOT NULL,
    version                             BIGINT        NOT NULL DEFAULT 0,
    CONSTRAINT pk_organization_setting PRIMARY KEY (id),
    CONSTRAINT uk_organization_setting_organization_id UNIQUE (organization_id),
    CONSTRAINT fk_organization_setting_organization_id FOREIGN KEY (organization_id) REFERENCES organization (id),
    CONSTRAINT ck_organization_setting_qty_threshold CHECK (adjustment_approval_qty_threshold BETWEEN 0 AND 10000),
    CONSTRAINT ck_organization_setting_value_threshold
        CHECK (adjustment_approval_value_threshold BETWEEN 0 AND 1000000),
    CONSTRAINT ck_organization_setting_reservation_minutes CHECK (checkout_reservation_minutes BETWEEN 5 AND 60),
    CONSTRAINT ck_organization_setting_online_cutoff CHECK (online_sale_cutoff_minutes BETWEEN 0 AND 1440),
    CONSTRAINT ck_organization_setting_no_show_policy
        CHECK (REGEXP_LIKE(no_show_refund_policy, '^(FULL_REFUND|PARTIAL_REFUND|NO_REFUND)$', 'c')),
    CONSTRAINT ck_organization_setting_no_show_percent
        CHECK ((no_show_refund_policy = 'PARTIAL_REFUND') = (no_show_refund_percent IS NOT NULL)
            AND (no_show_refund_percent IS NULL OR (no_show_refund_percent > 0 AND no_show_refund_percent < 100)))
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
