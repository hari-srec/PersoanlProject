-- Module: catalog (3.3) – ADR-036, permission-matrix.md §6 (OQ-53). Grants by code, never by ID.

INSERT INTO permission (code, module, description, created_at, created_by)
VALUES ('CATALOG_VIEW', 'catalog', 'View categories, HSN codes, GST rates, products, variants and prices (no costs)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_MANAGE', 'catalog', 'Manage categories, products, variants and images', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_TAX_MANAGE', 'catalog', 'Manage HSN codes and GST rates', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_PRICE_MANAGE', 'catalog', 'Schedule and cancel selling prices', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_COST_VIEW', 'catalog', 'View standard unit costs (confidential)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_COST_MANAGE', 'catalog', 'Schedule and cancel standard unit costs', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_AVAILABILITY_VIEW', 'catalog', 'View the branch catalog (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('CATALOG_AVAILABILITY_MANAGE', 'catalog', 'Manage branch availability and low-stock thresholds (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO role_permission (role_id, permission_id, created_at, created_by)
SELECT r.id, p.id, UTC_TIMESTAMP(6), 'SYSTEM'
FROM role r
         JOIN permission p ON
    (r.code = 'ORG_ADMIN' AND p.code IN ('CATALOG_VIEW', 'CATALOG_MANAGE', 'CATALOG_TAX_MANAGE', 'CATALOG_PRICE_MANAGE',
                                         'CATALOG_COST_VIEW', 'CATALOG_COST_MANAGE', 'CATALOG_AVAILABILITY_VIEW',
                                         'CATALOG_AVAILABILITY_MANAGE'))
        OR (r.code = 'BRANCH_MANAGER' AND p.code IN ('CATALOG_VIEW', 'CATALOG_AVAILABILITY_VIEW',
                                                     'CATALOG_AVAILABILITY_MANAGE'))
        OR (r.code = 'BRANCH_STAFF' AND p.code IN ('CATALOG_VIEW', 'CATALOG_AVAILABILITY_VIEW'));
