-- Module: organization (3.2) – ADR-036, permission-matrix.md §5.1
-- Grants are inserted by role and permission CODE, never by hard-coded IDs.

INSERT INTO permission (code, module, description, created_at, created_by)
VALUES ('ORGANIZATION_ORGANIZATION_MANAGE', 'organization',
        'Create, view, edit and deactivate organizations; read-only branch list of any organization', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_PROFILE_VIEW', 'organization', 'View own organization profile', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_PROFILE_MANAGE', 'organization', 'Edit own organization profile', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_SETTINGS_VIEW', 'organization', 'View organization settings', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_SETTINGS_MANAGE', 'organization', 'Edit organization settings', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_BRANCH_VIEW', 'organization', 'View branches (branch roles: assigned branches only)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_BRANCH_MANAGE', 'organization',
        'Create, edit, set opening hours, deactivate and reactivate branches', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_STAFF_VIEW', 'organization', 'View staff (managers: staff of their branches)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_STAFF_MANAGE', 'organization',
        'Create staff, edit profile, change role, assign branches, deactivate and reactivate', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('ORGANIZATION_STAFF_SECURITY_MANAGE', 'organization',
        'Unlock, reset password, list and revoke sessions of other staff', UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO role_permission (role_id, permission_id, created_at, created_by)
SELECT r.id, p.id, UTC_TIMESTAMP(6), 'SYSTEM'
FROM role r
         JOIN permission p ON
    (r.code = 'SUPER_ADMIN' AND p.code IN ('ORGANIZATION_ORGANIZATION_MANAGE', 'ORGANIZATION_STAFF_VIEW',
                                           'ORGANIZATION_STAFF_MANAGE', 'ORGANIZATION_STAFF_SECURITY_MANAGE'))
        OR (r.code = 'ORG_ADMIN' AND p.code IN ('ORGANIZATION_PROFILE_VIEW', 'ORGANIZATION_PROFILE_MANAGE',
                                                'ORGANIZATION_SETTINGS_VIEW', 'ORGANIZATION_SETTINGS_MANAGE',
                                                'ORGANIZATION_BRANCH_VIEW', 'ORGANIZATION_BRANCH_MANAGE',
                                                'ORGANIZATION_STAFF_VIEW', 'ORGANIZATION_STAFF_MANAGE',
                                                'ORGANIZATION_STAFF_SECURITY_MANAGE'))
        OR (r.code = 'BRANCH_MANAGER' AND p.code IN ('ORGANIZATION_PROFILE_VIEW', 'ORGANIZATION_SETTINGS_VIEW',
                                                     'ORGANIZATION_BRANCH_VIEW', 'ORGANIZATION_STAFF_VIEW',
                                                     'ORGANIZATION_STAFF_MANAGE', 'ORGANIZATION_STAFF_SECURITY_MANAGE'))
        OR (r.code = 'BRANCH_STAFF' AND p.code IN ('ORGANIZATION_PROFILE_VIEW', 'ORGANIZATION_BRANCH_VIEW'));
