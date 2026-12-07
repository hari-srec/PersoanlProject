-- Module: audit (3.1) – fix forward for V202612061600
-- The original checks used REGEXP, which follows the case-insensitive table collation (utf8mb4_0900_ai_ci) and
-- therefore accepted lower-case values such as 'stock_approved'. REGEXP_LIKE with match type 'c' is case-sensitive.

ALTER TABLE audit_log
    DROP CHECK ck_audit_log_action_format,
    DROP CHECK ck_audit_log_entity_type_format;

ALTER TABLE audit_log
    ADD CONSTRAINT ck_audit_log_action_format CHECK (REGEXP_LIKE(action, '^[A-Z][A-Z0-9_]*$', 'c')),
    ADD CONSTRAINT ck_audit_log_entity_type_format CHECK (REGEXP_LIKE(entity_type, '^[A-Z][A-Z0-9_]*$', 'c'));
