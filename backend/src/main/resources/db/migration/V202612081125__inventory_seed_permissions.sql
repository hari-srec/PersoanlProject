-- Module: inventory (3.4) – ADR-036, permission-matrix.md §7 (OQ-60). Grants by code, never by ID.

INSERT INTO permission (code, module, description, created_at, created_by)
VALUES ('INVENTORY_BATCH_VIEW', 'inventory', 'View branch stock, batches, expiring stock and movement history (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('INVENTORY_STOCK_RECEIVE', 'inventory', 'Receive stock into a new batch (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO role_permission (role_id, permission_id, created_at, created_by)
SELECT r.id, p.id, UTC_TIMESTAMP(6), 'SYSTEM'
FROM role r
         JOIN permission p ON p.code IN ('INVENTORY_BATCH_VIEW', 'INVENTORY_STOCK_RECEIVE')
WHERE r.code IN ('ORG_ADMIN', 'BRANCH_MANAGER', 'BRANCH_STAFF');
