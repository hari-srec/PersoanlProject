-- Module: inventory (3.4) – ADR-062, OQ-56: daily batch-number counter per branch (IST business date).
-- Incremented with INSERT … ON DUPLICATE KEY UPDATE last_number = LAST_INSERT_ID(last_number + 1).

CREATE TABLE inventory_batch_sequence
(
    organization_id BIGINT NOT NULL,
    branch_id       BIGINT NOT NULL,
    business_date   DATE   NOT NULL,
    last_number      INT    NOT NULL,
    CONSTRAINT pk_inventory_batch_sequence PRIMARY KEY (branch_id, business_date),
    CONSTRAINT fk_inventory_batch_sequence_org_branch FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id),
    CONSTRAINT ck_inventory_batch_sequence_value CHECK (last_number BETWEEN 1 AND 9999)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;
