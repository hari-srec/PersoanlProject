-- Module: auth (3.1) – AS-22, ADR-036, permission-matrix.md §2 and §3
-- Grants are inserted by role and permission CODE, never by hard-coded IDs.

INSERT INTO role (code, name, scope, display_order, created_at, created_by)
VALUES ('SUPER_ADMIN', 'Platform administrator', 'SYSTEM', 1, UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORG_ADMIN', 'Organization administrator', 'ORGANIZATION', 2, UTC_TIMESTAMP(6), 'SYSTEM'),
       ('BRANCH_MANAGER', 'Branch manager', 'BRANCH', 3, UTC_TIMESTAMP(6), 'SYSTEM'),
       ('BRANCH_STAFF', 'Branch staff', 'BRANCH', 4, UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO permission (code, module, description, created_at, created_by)
VALUES ('AUTH_PROFILE_VIEW_OWN', 'auth', 'View own staff profile, role and permissions', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('AUTH_PASSWORD_CHANGE_OWN', 'auth', 'Change own password', UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO role_permission (role_id, permission_id, created_at, created_by)
SELECT r.id, p.id, UTC_TIMESTAMP(6), 'SYSTEM'
FROM role r
         JOIN permission p ON p.code IN ('AUTH_PROFILE_VIEW_OWN', 'AUTH_PASSWORD_CHANGE_OWN')
WHERE r.code IN ('SUPER_ADMIN', 'ORG_ADMIN', 'BRANCH_MANAGER', 'BRANCH_STAFF');
