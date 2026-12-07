-- Module: auth (3.2) – fix forward for V202612071000 and V202612071050 (TD-20)
-- IN ('…') follows the case-insensitive column collation (utf8mb4_0900_ai_ci) and therefore accepted values such as
-- 'branch' or 'logout'. REGEXP_LIKE with match type 'c' is case-sensitive (same approach as V202612071100).

ALTER TABLE role
    DROP CHECK ck_role_scope;

ALTER TABLE role
    ADD CONSTRAINT ck_role_scope CHECK (REGEXP_LIKE(scope, '^(SYSTEM|ORGANIZATION|BRANCH)$', 'c'));

ALTER TABLE staff_session
    DROP CHECK ck_staff_session_revoked_reason;

ALTER TABLE staff_session
    ADD CONSTRAINT ck_staff_session_revoked_reason CHECK (revoked_reason IS NULL OR REGEXP_LIKE(revoked_reason,
        '^(LOGOUT|REUSE_DETECTED|PASSWORD_CHANGED|ACCOUNT_LOCKED|ACCOUNT_DEACTIVATED|ROLE_CHANGED|ADMIN_REVOKED)$',
        'c'));
