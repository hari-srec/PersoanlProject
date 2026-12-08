package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.infrastructure.security.RolePermissionCache;
import com.bakeflow.shared.security.RequiresPermission;
import com.bakeflow.support.IntegrationTest;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.core.importer.ImportOption;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * ADR-036: code, database and documentation/06-security/permission-matrix.md must agree. When a module adds
 * permissions, extend {@link #EXPECTED_GRANTS} together with the matrix document.
 */
@IntegrationTest
class RolePermissionMatrixIT {

    /** permission-matrix.md §3 (auth), §5.1 (organization), §6 (catalog) and §7 (inventory). */
    private static final Map<String, Set<String>> EXPECTED_GRANTS = Map.of(
            "SUPER_ADMIN",
            Set.of(
                    "AUTH_PROFILE_VIEW_OWN",
                    "AUTH_PASSWORD_CHANGE_OWN",
                    "ORGANIZATION_ORGANIZATION_MANAGE",
                    "ORGANIZATION_STAFF_VIEW",
                    "ORGANIZATION_STAFF_MANAGE",
                    "ORGANIZATION_STAFF_SECURITY_MANAGE"),
            "ORG_ADMIN",
            Set.of(
                    "AUTH_PROFILE_VIEW_OWN",
                    "AUTH_PASSWORD_CHANGE_OWN",
                    "ORGANIZATION_PROFILE_VIEW",
                    "ORGANIZATION_PROFILE_MANAGE",
                    "ORGANIZATION_SETTINGS_VIEW",
                    "ORGANIZATION_SETTINGS_MANAGE",
                    "ORGANIZATION_BRANCH_VIEW",
                    "ORGANIZATION_BRANCH_MANAGE",
                    "ORGANIZATION_STAFF_VIEW",
                    "ORGANIZATION_STAFF_MANAGE",
                    "ORGANIZATION_STAFF_SECURITY_MANAGE",
                    "CATALOG_VIEW",
                    "CATALOG_MANAGE",
                    "CATALOG_TAX_MANAGE",
                    "CATALOG_PRICE_MANAGE",
                    "CATALOG_COST_VIEW",
                    "CATALOG_COST_MANAGE",
                    "CATALOG_AVAILABILITY_VIEW",
                    "CATALOG_AVAILABILITY_MANAGE",
                    "INVENTORY_BATCH_VIEW",
                    "INVENTORY_STOCK_RECEIVE",
                    "INVENTORY_ADJUSTMENT_RECORD",
                    "INVENTORY_ADJUSTMENT_APPROVE",
                    "INVENTORY_EXPIRY_WRITE_OFF",
                    "INVENTORY_BATCH_BLOCK"),
            "BRANCH_MANAGER",
            Set.of(
                    "AUTH_PROFILE_VIEW_OWN",
                    "AUTH_PASSWORD_CHANGE_OWN",
                    "ORGANIZATION_PROFILE_VIEW",
                    "ORGANIZATION_SETTINGS_VIEW",
                    "ORGANIZATION_BRANCH_VIEW",
                    "ORGANIZATION_STAFF_VIEW",
                    "ORGANIZATION_STAFF_MANAGE",
                    "ORGANIZATION_STAFF_SECURITY_MANAGE",
                    "CATALOG_VIEW",
                    "CATALOG_AVAILABILITY_VIEW",
                    "CATALOG_AVAILABILITY_MANAGE",
                    "INVENTORY_BATCH_VIEW",
                    "INVENTORY_STOCK_RECEIVE",
                    "INVENTORY_ADJUSTMENT_RECORD",
                    "INVENTORY_ADJUSTMENT_APPROVE",
                    "INVENTORY_EXPIRY_WRITE_OFF",
                    "INVENTORY_BATCH_BLOCK"),
            "BRANCH_STAFF",
            Set.of(
                    "AUTH_PROFILE_VIEW_OWN",
                    "AUTH_PASSWORD_CHANGE_OWN",
                    "ORGANIZATION_PROFILE_VIEW",
                    "ORGANIZATION_BRANCH_VIEW",
                    "CATALOG_VIEW",
                    "CATALOG_AVAILABILITY_VIEW",
                    "INVENTORY_BATCH_VIEW",
                    "INVENTORY_STOCK_RECEIVE",
                    "INVENTORY_ADJUSTMENT_RECORD",
                    "INVENTORY_EXPIRY_WRITE_OFF"));

    private static JavaClasses mainClasses;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    RolePermissionCache cache;

    @BeforeAll
    static void importMainClasses() {
        mainClasses = new ClassFileImporter()
                .withImportOption(ImportOption.Predefined.DO_NOT_INCLUDE_TESTS)
                .importPackages("com.bakeflow");
    }

    @Test
    void rolesMatchTheMatrix() {
        List<Map<String, Object>> roles =
                jdbc.queryForList("SELECT code, scope, display_order FROM role ORDER BY display_order");
        assertThat(roles)
                .extracting(r -> r.get("code") + "/" + r.get("scope") + "/" + r.get("display_order"))
                .containsExactly(
                        "SUPER_ADMIN/SYSTEM/1",
                        "ORG_ADMIN/ORGANIZATION/2",
                        "BRANCH_MANAGER/BRANCH/3",
                        "BRANCH_STAFF/BRANCH/4");
    }

    @Test
    void everyPermissionConstantExistsInTheDatabaseAndViceVersa() throws IllegalAccessException {
        Set<String> inCode = permissionConstants();
        Set<String> inDatabase = new TreeSet<>(jdbc.queryForList("SELECT code FROM permission", String.class));

        assertThat(inCode)
                .as("permission constants found in *Permissions classes")
                .isNotEmpty();
        assertThat(inDatabase).isEqualTo(inCode);
    }

    @Test
    void everyRequiresPermissionValueExistsInTheDatabase() {
        Set<String> inDatabase = new TreeSet<>(jdbc.queryForList("SELECT code FROM permission", String.class));
        Set<String> used = new TreeSet<>();
        mainClasses.forEach(c -> c.getMethods()
                .forEach(m -> m.tryGetAnnotationOfType(RequiresPermission.class).ifPresent(a -> used.add(a.value()))));

        assertThat(inDatabase).containsAll(used);
    }

    @Test
    void grantsMatchTheMatrix() {
        Map<String, Set<String>> inDatabase = new HashMap<>();
        jdbc.query(
                "SELECT r.code AS role_code, p.code AS permission_code FROM role_permission rp"
                        + " JOIN role r ON r.id = rp.role_id JOIN permission p ON p.id = rp.permission_id",
                rs -> {
                    inDatabase
                            .computeIfAbsent(rs.getString("role_code"), k -> new TreeSet<>())
                            .add(rs.getString("permission_code"));
                });

        assertThat(inDatabase).isEqualTo(EXPECTED_GRANTS);
    }

    @Test
    void cacheServesTheSameGrants() {
        assertThat(cache.roleCodes()).containsExactlyInAnyOrderElementsOf(EXPECTED_GRANTS.keySet());
        EXPECTED_GRANTS.forEach((role, permissions) ->
                assertThat(cache.permissionsOf(role)).as(role).contains(permissions));
        assertThat(cache.permissionsOf("CUSTOMER")).isEmpty();
    }

    /** Public static final String fields of every class named *Permissions in production code. */
    private static Set<String> permissionConstants() throws IllegalAccessException {
        Set<String> codes = new TreeSet<>();
        for (JavaClass javaClass : mainClasses) {
            if (!javaClass.getSimpleName().endsWith("Permissions")) {
                continue;
            }
            for (Field field : javaClass.reflect().getDeclaredFields()) {
                int mod = field.getModifiers();
                if (Modifier.isPublic(mod)
                        && Modifier.isStatic(mod)
                        && Modifier.isFinal(mod)
                        && field.getType() == String.class) {
                    codes.add((String) field.get(null));
                }
            }
        }
        return codes;
    }
}
