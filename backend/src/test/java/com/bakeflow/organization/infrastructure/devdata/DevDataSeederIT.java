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
