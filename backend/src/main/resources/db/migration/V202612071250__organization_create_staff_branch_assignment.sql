-- Module: organization (3.2) – FR-ADM-03, FR-BR-38, BR-14, ADR-049
-- Which branches a staff member works in. The composite foreign keys make the database reject an assignment
-- across organizations. Rows are deleted on unassignment; the history is in audit_log.

CREATE TABLE staff_branch_assignment
(
    id              BIGINT      NOT NULL AUTO_INCREMENT,
    organization_id BIGINT      NOT NULL,
    staff_user_id   BIGINT      NOT NULL,
    branch_id       BIGINT      NOT NULL,
    created_at      DATETIME(6) NOT NULL,
    created_by      VARCHAR(64) NOT NULL,
    CONSTRAINT pk_staff_branch_assignment PRIMARY KEY (id),
    CONSTRAINT uk_staff_branch_assignment_staff_user_id_branch_id UNIQUE (staff_user_id, branch_id),
    CONSTRAINT fk_staff_branch_assignment_org_staff
        FOREIGN KEY (organization_id, staff_user_id) REFERENCES staff_user (organization_id, id),
    CONSTRAINT fk_staff_branch_assignment_org_branch
        FOREIGN KEY (organization_id, branch_id) REFERENCES branch (organization_id, id)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_0900_ai_ci;

CREATE INDEX idx_staff_branch_assignment_branch_id ON staff_branch_assignment (branch_id);
CREATE INDEX idx_staff_branch_assignment_org_staff ON staff_branch_assignment (organization_id, staff_user_id);
CREATE INDEX idx_staff_branch_assignment_org_branch ON staff_branch_assignment (organization_id, branch_id);
