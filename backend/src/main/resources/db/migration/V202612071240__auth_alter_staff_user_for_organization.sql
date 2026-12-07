-- Module: auth (3.2) – ADR-035, ADR-049, ADR-051
-- Foreign key to organization (planned in ADR-035), composite unique key as target for staff_branch_assignment,
-- and the expiry of temporary passwords. Existing rows: only the bootstrap SUPER_ADMIN (organization_id NULL).

ALTER TABLE staff_user
    ADD COLUMN temporary_password_expires_at DATETIME(6) NULL AFTER is_password_change_required,
    ADD CONSTRAINT uk_staff_user_organization_id_id UNIQUE (organization_id, id),
    ADD CONSTRAINT fk_staff_user_organization_id FOREIGN KEY (organization_id) REFERENCES organization (id);
