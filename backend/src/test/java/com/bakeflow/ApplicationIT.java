package com.bakeflow;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.bakeflow.support.IntegrationTest;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/**
 * The whole application starts against a real MySQL 8.4: Flyway applies all migrations and Hibernate's
 * {@code ddl-auto=validate} accepts every entity (a failure would stop the context from loading).
 */
@IntegrationTest
class ApplicationIT {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    MockMvc mvc;

    @Test
    void runsOnMysql84InUtc() {
        assertThat(jdbc.queryForObject("SELECT VERSION()", String.class)).startsWith("8.4");
        assertThat(jdbc.queryForObject("SELECT @@session.time_zone", String.class))
                .isIn("+00:00", "UTC", "SYSTEM");
    }

    @Test
    void flywayAppliedAllMigrationsSuccessfully() {
        List<String> versions = jdbc.queryForList(
                "SELECT version FROM flyway_schema_history WHERE success = 1 ORDER BY installed_rank", String.class);
        assertThat(versions).contains("202612061600");
        Integer failed =
                jdbc.queryForObject("SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0", Integer.class);
        assertThat(failed).isZero();
    }

    @Test
    void healthIsUpAndPublicEndpointsWorkThroughTheFullStack() throws Exception {
        mvc.perform(get("/actuator/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
        mvc.perform(get("/api/v1/system/info"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.applicationName").value("bakeflow"));
        mvc.perform(get("/api/v1/anything-else"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("SHARED_UNAUTHORIZED"));
    }
}
