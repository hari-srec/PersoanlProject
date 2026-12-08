-- Module: inventory (3.5) – OQ-15, AS-56: which batches each request line drew from (invoice lines are split per
-- batch). Insert-only. Batch number and expiry are copied, so a replayed allocation is rebuilt from these rows alone.

CREATE TABLE stock_allocation_item
(
    id              BIGINT NOT NULL AUTO_INCREMENT,
    organization_id BIGINT NOT NULL,
    allocation_id   BIGINT NOT NULL,
    line_no         INT    NOT NULL,
    variant_id      BIGINT NOT NULL,
    batch_id        BIGINT      NOT NULL,
    batch_number    VARCHAR(16) NOT NULL,
    batch_expires_at DATETIME(6) NOT NULL,
    quantity        INT         NOT NULL,
    CONSTRAINT pk_stock_allocation_item PRIMARY KEY (id),
    CONSTRAINT uk_stock_allocation_item_line_batch UNIQUE (allocation_id, line_no, batch_id),
    CONSTRAINT fk_stock_allocation_item_org_allocation FOREIGN KEY (organization_id, allocation_id) REFERENCES stock_allocation (organization_id, id),
    CONSTRAINT fk_stock_allocation_item_org_batch FOREIGN KEY (organization_id, batch_id) REFERENCES inventory_batch (organization_id, id),
    CONSTRAINT ck_stock_allocation_item_quantity CHECK (quantity > 0),
    CONSTRAINT ck_stock_allocation_item_line_no CHECK (line_no >= 0)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
