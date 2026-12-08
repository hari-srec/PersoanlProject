-- Module: inventory (3.6) – ADR-036, permission-matrix.md §7 (OQ-64, OQ-67). Grants by code, never by ID.

INSERT INTO permission (code, module, description, created_at, created_by)
VALUES ('INVENTORY_ADJUSTMENT_RECORD', 'inventory', 'Request stock adjustments and see own (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('INVENTORY_ADJUSTMENT_APPROVE', 'inventory', 'Approve or reject others'' pending stock adjustments (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('INVENTORY_EXPIRY_WRITE_OFF', 'inventory', 'Write off expired stock (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM'),
       ('INVENTORY_BATCH_BLOCK', 'inventory', 'Block and unblock batches (branch-scoped)', UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO role_permission (role_id, permission_id, created_at, created_by)
SELECT r.id, p.id, UTC_TIMESTAMP(6), 'SYSTEM'
FROM role r
         JOIN permission p ON
    (r.code IN ('ORG_ADMIN', 'BRANCH_MANAGER') AND p.code IN ('INVENTORY_ADJUSTMENT_RECORD', 'INVENTORY_ADJUSTMENT_APPROVE',
                                                              'INVENTORY_EXPIRY_WRITE_OFF', 'INVENTORY_BATCH_BLOCK'))
        OR (r.code = 'BRANCH_STAFF' AND p.code IN ('INVENTORY_ADJUSTMENT_RECORD', 'INVENTORY_EXPIRY_WRITE_OFF'));
