-- Module: organization (3.2) – fix forward for V202612071210
-- ck_organization_setting_no_show_percent compared no_show_refund_policy = 'PARTIAL_REFUND', which is
-- case-insensitive under utf8mb4_0900_ai_ci. Harmless today (ck_organization_setting_no_show_policy only allows
-- upper case), but every string comparison in a check must be case-sensitive (CheckConstraintCaseSensitivityIT).

ALTER TABLE organization_setting
    DROP CHECK ck_organization_setting_no_show_percent;

ALTER TABLE organization_setting
    ADD CONSTRAINT ck_organization_setting_no_show_percent
        CHECK (REGEXP_LIKE(no_show_refund_policy, '^PARTIAL_REFUND$', 'c') = (no_show_refund_percent IS NOT NULL)
            AND (no_show_refund_percent IS NULL OR (no_show_refund_percent > 0 AND no_show_refund_percent < 100)));
