-- TEST ONLY (src/test/resources): organization 1 used by existing fixtures (staff rows with organization_id = 1),
-- now that staff_user.organization_id references organization (3.2). GSTIN has a valid check digit.

INSERT INTO organization (id, legal_name, display_name, gstin, address_line1, city, pincode, phone, email,
                          created_at, created_by, updated_at, updated_by)
VALUES (1, 'Test Bakery Private Limited', 'Test Bakery', '33AABCC1234D1ZI', '1 Test Street', 'Chennai', '600001',
        '+914400000001', 'test@bakery.test', UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM');

INSERT INTO organization_setting (organization_id, created_at, created_by, updated_at, updated_by)
VALUES (1, UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM');
