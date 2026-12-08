package com.bakeflow.organization.infrastructure.devdata;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthApi;
import com.bakeflow.support.TestcontainersConfiguration;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.DefaultApplicationArguments;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.json.JsonMapper;

/**
 * The dev seeder with the real {@code dev} profile (plus {@code test} for the test database): its own context and
 * container, because the profile changes the beans. Proves it seeds once, is idempotent and the documented users can
 * log in with the dev password without a forced change.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles({"test", "dev"})
@Import(TestcontainersConfiguration.class)
class DevDataSeederIT {

    @Autowired
    DevDataSeeder seeder;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Test
    void seedsOnceWithBranchesAndOneUserPerRoleAndIsIdempotent() throws Exception {
        assertCounts();
        seeder.run(new DefaultApplicationArguments());
        assertCounts();

        List<String> codes = jdbc.queryForList(
                "SELECT b.code FROM branch b JOIN organization o ON o.id = b.organization_id WHERE o.display_name = ?"
                        + " ORDER BY b.code",
                String.class,
                DevDataSeeder.ORGANIZATION);
        assertThat(codes).containsExactly("ANN", "TNG", "VEL");

        AuthApi auth = new AuthApi(mvc, json);
        for (String username : DevDataSeeder.USERS.keySet()) {
            MvcResult login = auth.login(username, "warm bread at dawn");
            assertThat(login.getResponse().getStatus()).as(username).isEqualTo(200);
            assertThat(auth.body(login).at("/user/passwordChangeRequired").asBoolean())
                    .as(username)
                    .isFalse();
            assertThat(auth.body(login).at("/user/role/code").asString())
                    .isEqualTo(DevDataSeeder.USERS.get(username).getFirst());
        }
        // catalog seeder (3.3) ran after the organization seeder
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM category c JOIN organization o ON o.id = c.organization_id"
                                + " WHERE o.display_name = ?",
                        Integer.class,
                        DevDataSeeder.ORGANIZATION))
                .isEqualTo(6);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM product_variant v JOIN organization o ON o.id = v.organization_id"
                                + " WHERE o.display_name = ?",
                        Integer.class,
                        DevDataSeeder.ORGANIZATION))
                .isGreaterThanOrEqualTo(20);
        assertThat(jdbc.queryForList(
                        "SELECT description FROM hsn_code h JOIN organization o ON o.id = h.organization_id"
                                + " WHERE o.display_name = ?",
                        String.class,
                        DevDataSeeder.ORGANIZATION))
                .allMatch(d -> d.contains("PLACEHOLDER"));
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM branch_variant_availability a JOIN branch b ON b.id = a.branch_id"
                                + " WHERE b.code = 'ANN' AND a.available_pos = TRUE AND b.organization_id = (SELECT id FROM organization"
                                + " WHERE display_name = ?)",
                        Integer.class,
                        DevDataSeeder.ORGANIZATION))
                .isGreaterThan(15);
        // inventory seeder (3.4) ran after the catalog seeder: fresh, expiring and expired batches at every branch
        for (String code : List.of("ANN", "TNG", "VEL")) {
            String branch = "(SELECT b.id FROM branch b JOIN organization o ON o.id = b.organization_id"
                    + " WHERE o.display_name = '" + DevDataSeeder.ORGANIZATION + "' AND b.code = '" + code + "')";
            assertThat(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM inventory_batch WHERE branch_id = " + branch
                                    + " AND expires_at > UTC_TIMESTAMP(6) + INTERVAL 1 DAY",
                            Integer.class))
                    .as(code + " fresh")
                    .isPositive();
            assertThat(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM inventory_batch WHERE branch_id = " + branch
                                    + " AND expires_at BETWEEN UTC_TIMESTAMP(6) AND UTC_TIMESTAMP(6) + INTERVAL 5 HOUR",
                            Integer.class))
                    .as(code + " expiring within hours")
                    .isPositive();
            assertThat(jdbc.queryForObject(
                            "SELECT COUNT(*) FROM inventory_batch WHERE branch_id = " + branch
                                    + " AND expires_at < UTC_TIMESTAMP(6)",
                            Integer.class))
                    .as(code + " expired")
                    .isPositive();
        }
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM stock_movement WHERE movement_type = 'SALE_OUT'", Integer.class))
                .isPositive();
        com.bakeflow.inventory.LedgerReconciliation.assertBalanced(jdbc);
        Integer created = jdbc.queryForObject(
                "SELECT COUNT(*) FROM audit_log WHERE action = 'STAFF_CREATED' AND created_by = 'SYSTEM'",
                Integer.class);
        assertThat(created).isEqualTo(DevDataSeeder.USERS.size());
    }

    private void assertCounts() {
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM organization WHERE display_name = ?",
                        Integer.class,
                        DevDataSeeder.ORGANIZATION))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM staff_user WHERE username IN ('org.admin','tng.manager','tng.staff','ann.staff')",
                        Integer.class))
                .isEqualTo(4);
    }
}
