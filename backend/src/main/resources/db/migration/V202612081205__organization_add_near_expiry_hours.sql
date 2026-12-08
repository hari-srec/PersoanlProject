-- Module: organization (3.6) – OQ-63, ADR-068: near-expiry window for inventory alerts, per organization.

ALTER TABLE organization_setting
    ADD COLUMN near_expiry_hours INT NOT NULL DEFAULT 4 AFTER online_sale_cutoff_minutes,
    ADD CONSTRAINT ck_organization_setting_near_expiry_hours CHECK (near_expiry_hours BETWEEN 1 AND 72);
