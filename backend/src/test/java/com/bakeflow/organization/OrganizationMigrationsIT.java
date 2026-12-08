package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.auth.TestStaff;
import com.bakeflow.auth.domain.StaffUser;
import com.bakeflow.auth.infrastructure.persistence.RoleRepository;
import com.bakeflow.auth.infrastructure.persistence.StaffUserRepository;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.DailyHours;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationSetting;
import com.bakeflow.organization.domain.StaffBranchAssignment;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.support.IntegrationTest;
import java.time.DayOfWeek;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Database-level guarantees of the organization tables (data-dictionary §5) and the entity mappings. */
@IntegrationTest
class OrganizationMigrationsIT {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    OrganizationRepository organizations;

    @Autowired
    OrganizationSettingRepository settings;

    @Autowired
    BranchRepository branches;

    @Autowired
    StaffBranchAssignmentRepository assignments;

    @Autowired
    StaffUserRepository staffUsers;

    @Autowired
    RoleRepository roles;

    @Test
    void organizationTablesExistAndTestOrganizationIsSeeded() {
        List<String> tables = jdbc.queryForList(
                "SELECT table_name FROM information_schema.tables WHERE table_schema = DATABASE() AND table_name IN"
                        + " ('organization','organization_setting','branch','branch_opening_hours',"
                        + "'staff_branch_assignment') ORDER BY table_name",
                String.class);
        assertThat(tables)
                .containsExactly(
                        "branch",
                        "branch_opening_hours",
                        "organization",
                        "organization_setting",
                        "staff_branch_assignment");

        Organization seeded =
                organizations.findById(TestOrganizations.TEST_ORGANIZATION_ID).orElseThrow();
        assertThat(seeded.getGstin().value()).isEqualTo("33AABCC1234D1ZI");
        assertThat(settings.findByOrganizationId(1L)).isPresent();
    }

    @Test
    void gstinChecksAreCaseSensitiveAndMatchTheStateCode() {
        assertThat(insertOrganization(TestOrganizations.randomGstin(), "33")).isEqualTo(1);

        String lower = TestOrganizations.randomGstin().toLowerCase();
        assertCheckViolated(() -> insertOrganization(lower, "33"), "ck_organization_gstin_format");
        assertCheckViolated(
                () -> insertOrganization(TestOrganizations.randomGstin(), "29"), "ck_organization_gstin_state");
        assertCheckViolated(() -> insertOrganization("33AABCC1234D1AI", "33"), "ck_organization_gstin_format");
    }

    @Test
    void gstinIsUnique() {
        String gstin = TestOrganizations.randomGstin();
        insertOrganization(gstin, "33");
        assertThatThrownBy(() -> insertOrganization(gstin, "33"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_organization_gstin");
    }

    @Test
    void settingsChecks() {
        long organizationId = newOrganizationWithoutSettings();

        assertCheckViolated(
                () -> insertSetting(organizationId, "adjustment_approval_qty_threshold", "10001"),
                "ck_organization_setting_qty_threshold");
        assertCheckViolated(
                () -> insertSetting(organizationId, "adjustment_approval_value_threshold", "1000000.01"),
                "ck_organization_setting_value_threshold");
        assertCheckViolated(
                () -> insertSetting(organizationId, "checkout_reservation_minutes", "4"),
                "ck_organization_setting_reservation_minutes");
        assertCheckViolated(
                () -> insertSetting(organizationId, "online_sale_cutoff_minutes", "1441"),
                "ck_organization_setting_online_cutoff");
        assertCheckViolated(
                () -> insertSetting(organizationId, "near_expiry_hours", "0"),
                "ck_organization_setting_near_expiry_hours");
        assertCheckViolated(
                () -> insertSetting(organizationId, "no_show_refund_policy", "'full_refund'"),
                "ck_organization_setting_no_show_policy");
        assertCheckViolated(
                () -> insertSetting(organizationId, "no_show_refund_percent", "50"),
                "ck_organization_setting_no_show_percent");
        assertCheckViolated(
                () -> insertSettingPartial(organizationId, "NULL"), "ck_organization_setting_no_show_percent");
        assertCheckViolated(
                () -> insertSettingPartial(organizationId, "100"), "ck_organization_setting_no_show_percent");
        assertCheckViolated(() -> insertSettingPartial(organizationId, "0"), "ck_organization_setting_no_show_percent");

        // case-sensitive (V202612071210 policy check, V202612071410 percent check)
        assertCheckViolated(
                () -> insertSetting(organizationId, "no_show_refund_policy", "'no_refund'"),
                "ck_organization_setting_no_show_policy");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO organization_setting (organization_id, no_show_refund_policy,"
                        + " no_show_refund_percent, created_at, created_by, updated_at, updated_by) VALUES ("
                        + organizationId + ", 'partial_refund', 40, UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6),"
                        + " 'SYSTEM')"))
                .as("lower-case policy fails the policy and the percent check (MySQL reports one of them)")
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("Check constraint 'ck_organization_setting_no_show_");

        assertThat(insertSettingPartial(organizationId, "40")).isEqualTo(1);
        assertThatThrownBy(() -> insertSetting(organizationId, "checkout_reservation_minutes", "15"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_organization_setting_organization_id");
    }

    @Test
    void branchCodeIsThreeCapitalLettersAndUniquePerOrganizationIncludingInactive() {
        long organizationId = newOrganizationWithoutSettings();
        long otherOrganizationId = newOrganizationWithoutSettings();

        assertCheckViolated(() -> insertBranch(organizationId, "ann", "Lower", true), "ck_branch_code_format");
        assertCheckViolated(() -> insertBranch(organizationId, "A1N", "Digit", true), "ck_branch_code_format");

        insertBranch(organizationId, "ANN", "Anna Nagar", false); // inactive
        assertThatThrownBy(() -> insertBranch(organizationId, "ANN", "Anna Nagar 2", true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_branch_organization_id_code");
        assertThatThrownBy(() -> insertBranch(organizationId, "ANX", "Anna Nagar", true))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_branch_organization_id_name");
        assertThat(insertBranch(otherOrganizationId, "ANN", "Anna Nagar", true))
                .as("same code in another organization")
                .isEqualTo(1);
    }

    @Test
    void openingHoursMustBeConsistent() {
        long organizationId = newOrganizationWithoutSettings();
        insertBranch(organizationId, "VEL", "Velachery", true);
        Long branchId = jdbc.queryForObject(
                "SELECT id FROM branch WHERE organization_id = ? AND code = 'VEL'", Long.class, organizationId);

        assertCheckViolated(
                () -> insertHours(branchId, 8, "FALSE", "'07:00'", "'21:00'"), "ck_branch_opening_hours_day");
        assertCheckViolated(
                () -> insertHours(branchId, 1, "FALSE", "'09:00'", "'09:00'"), "ck_branch_opening_hours_times");
        assertCheckViolated(
                () -> insertHours(branchId, 1, "FALSE", "'22:00'", "'02:00'"), "ck_branch_opening_hours_times");
        assertCheckViolated(() -> insertHours(branchId, 1, "TRUE", "'09:00'", "NULL"), "ck_branch_opening_hours_times");
        assertCheckViolated(() -> insertHours(branchId, 1, "FALSE", "NULL", "NULL"), "ck_branch_opening_hours_times");

        assertThat(insertHours(branchId, 1, "TRUE", "NULL", "NULL")).isEqualTo(1);
        assertThatThrownBy(() -> insertHours(branchId, 1, "FALSE", "'07:00'", "'21:00'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_branch_opening_hours_branch_id_day_of_week");
    }

    @Test
    void compositeForeignKeysRejectAssignmentsAcrossOrganizations() {
        StaffUser staff = TestStaff.create(staffUsers, roles, "BRANCH_STAFF", "assign"); // organization 1
        long otherOrganizationId = newOrganizationWithoutSettings();
        insertBranch(otherOrganizationId, "TNG", "T. Nagar", true);
        Long foreignBranchId = jdbc.queryForObject(
                "SELECT id FROM branch WHERE organization_id = ? AND code = 'TNG'", Long.class, otherOrganizationId);

        // claiming organization 1 fails on the branch FK, claiming the other organization fails on the staff FK
        assertThatThrownBy(() -> insertAssignment(1L, staff.getId(), foreignBranchId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_staff_branch_assignment_org_branch");
        assertThatThrownBy(() -> insertAssignment(otherOrganizationId, staff.getId(), foreignBranchId))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_staff_branch_assignment_org_staff");
    }

    @Test
    void staffUserOrganizationMustExist() {
        assertThatThrownBy(() -> jdbc.update(
                        "INSERT INTO staff_user (organization_id, role_id, username, full_name,"
                                + " password_hash, password_changed_at, created_at, created_by, updated_at, updated_by)"
                                + " SELECT 999999, id, ?, 'Ghost', 'x', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), 'SYSTEM',"
                                + " UTC_TIMESTAMP(6), 'SYSTEM' FROM role WHERE code = 'BRANCH_STAFF'",
                        "ghost." + shortId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_staff_user_organization_id");
    }

    @Test
    void entitiesRoundTripThroughScopedRepositories() {
        Organization organization = TestOrganizations.create(organizations, settings, "Roundtrip Bakes");
        Long organizationId = organization.getId();
        List<DailyHours> week = new ArrayList<>(Branch.defaultWeek());
        week.set(6, DailyHours.closedOn(DayOfWeek.SUNDAY));
        Branch branch = branches.save(Branch.create(
                organizationId, "RTB", "Roundtrip", TestOrganizations.ADDRESS, "+914400000004", true, false, week));
        StaffUser staff = TestStaff.create(staffUsers, roles, "BRANCH_STAFF", "roundtrip"); // organization 1
        Branch testOrgBranch =
                TestOrganizations.createBranch(branches, 1L, uniqueCodeInTestOrganization(), "RT " + shortId());
        assignments.save(StaffBranchAssignment.of(1L, staff.getId(), testOrgBranch));

        tx.executeWithoutResult(status -> {
            Branch found = branches.findByIdAndOrganizationId(branch.getId(), organizationId)
                    .orElseThrow();
            assertThat(found.getCode()).isEqualTo("RTB");
            assertThat(found.getCreatedBy()).isEqualTo("SYSTEM");
            assertThat(found.getOpeningHours()).hasSize(7);
            assertThat(found.getOpeningHours().get(0).opensAt()).isEqualTo(LocalTime.of(7, 0));
            assertThat(found.getOpeningHours().get(6).closed()).isTrue();

            found.replaceOpeningHours(Branch.defaultWeek());
        });
        Integer hourRows = jdbc.queryForObject(
                "SELECT COUNT(*) FROM branch_opening_hours WHERE branch_id = ?", Integer.class, branch.getId());
        assertThat(hourRows).as("updated in place, never duplicated").isEqualTo(7);

        assertThat(branches.findByIdAndOrganizationId(branch.getId(), 1L))
                .as("another organization's branch is never found")
                .isEmpty();
        assertThat(branches.existsByOrganizationIdAndCode(organizationId, "RTB"))
                .isTrue();
        assertThat(branches.findAllByOrganizationIdOrderByNameAsc(organizationId))
                .extracting(Branch::getCode)
                .containsExactly("RTB");

        OrganizationSetting setting =
                settings.findByOrganizationId(organizationId).orElseThrow();
        assertThat(setting.getNoShowRefundPolicy()).isEqualTo(NoShowRefundPolicy.FULL_REFUND);
        assertThat(setting.getAdjustmentApprovalValueThreshold()).isEqualByComparingTo("500.00");

        List<StaffBranchAssignment> staffAssignments =
                assignments.findAllByOrganizationIdAndStaffUserId(1L, staff.getId());
        assertThat(staffAssignments).singleElement().satisfies(a -> {
            assertThat(a.getBranchId()).isEqualTo(testOrgBranch.getId());
            assertThat(a.getCreatedAt()).isNotNull();
            assertThat(a.getCreatedBy()).isEqualTo("SYSTEM");
        });
        assertThat(assignments.findAllByOrganizationIdAndStaffUserId(organizationId, staff.getId()))
                .isEmpty();
    }

    @Test
    void organizationRowCanBeLockedForUpdate() {
        Organization organization = TestOrganizations.create(organizations, settings, "Locking Bakes");

        Boolean active = tx.execute(status -> organizations
                .findByIdForUpdate(organization.getId())
                .map(Organization::isActive)
                .orElseThrow());

        assertThat(active).isTrue();
        assertThat(organizations.existsByGstin(organization.getGstin().value())).isTrue();
        assertThat(organizations.existsByGstinAndIdNot(organization.getGstin().value(), organization.getId()))
                .isFalse();
    }

    private String uniqueCodeInTestOrganization() {
        String code;
        do {
            code = TestOrganizations.randomBranchCode();
        } while (branches.existsByOrganizationIdAndCode(1L, code));
        return code;
    }

    private static void assertCheckViolated(ThrowingCallable insert, String constraintName) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("Check constraint '" + constraintName + "' is violated");
    }

    private int insertOrganization(String gstin, String stateCode) {
        return jdbc.update(
                "INSERT INTO organization (legal_name, display_name, gstin, state_code, address_line1, city, pincode,"
                        + " phone, email, created_at, created_by, updated_at, updated_by) VALUES ('L', 'D', ?, ?,"
                        + " 'Street', 'Chennai', '600001', '+914400000001', 'x@y.test', UTC_TIMESTAMP(6), 'SYSTEM',"
                        + " UTC_TIMESTAMP(6), 'SYSTEM')",
                gstin,
                stateCode);
    }

    private long newOrganizationWithoutSettings() {
        String gstin = TestOrganizations.randomGstin();
        insertOrganization(gstin, "33");
        Long id = jdbc.queryForObject("SELECT id FROM organization WHERE gstin = ?", Long.class, gstin);
        assertThat(id).isNotNull();
        return id;
    }

    private int insertSetting(long organizationId, String column, String valueSql) {
        return jdbc.update("INSERT INTO organization_setting (organization_id, " + column
                + ", created_at, created_by, updated_at, updated_by) VALUES (" + organizationId + ", " + valueSql
                + ", UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')");
    }

    private int insertSettingPartial(long organizationId, String percentSql) {
        return jdbc.update("INSERT INTO organization_setting (organization_id, no_show_refund_policy,"
                + " no_show_refund_percent, created_at, created_by, updated_at, updated_by) VALUES ("
                + organizationId + ", 'PARTIAL_REFUND', " + percentSql
                + ", UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')");
    }

    private int insertBranch(long organizationId, String code, String name, boolean active) {
        return jdbc.update(
                "INSERT INTO branch (organization_id, code, name, address_line1, city, pincode, phone, is_active,"
                        + " created_at, created_by, updated_at, updated_by) VALUES (?, ?, ?, 'Street', 'Chennai',"
                        + " '600001', '+914400000001', ?, UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')",
                organizationId,
                code,
                name,
                active);
    }

    private int insertHours(Long branchId, int day, String closedSql, String opensSql, String closesSql) {
        return jdbc.update("INSERT INTO branch_opening_hours (branch_id, day_of_week, is_closed, opens_at, closes_at,"
                + " created_at, created_by, updated_at, updated_by) VALUES (" + branchId + ", " + day + ", "
                + closedSql + ", " + opensSql + ", " + closesSql
                + ", UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')");
    }

    private int insertAssignment(Long organizationId, Long staffUserId, Long branchId) {
        return jdbc.update(
                "INSERT INTO staff_branch_assignment (organization_id, staff_user_id, branch_id, created_at,"
                        + " created_by) VALUES (?, ?, ?, UTC_TIMESTAMP(6), 'SYSTEM')",
                organizationId,
                staffUserId,
                branchId);
    }

    private static String shortId() {
        return UUID.randomUUID().toString().substring(0, 8);
    }
}
