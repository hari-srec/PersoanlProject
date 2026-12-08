package com.bakeflow.auth;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.application.SessionPurgeService;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.support.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.json.JsonMapper;

/** TD-14, OQ-65: sessions and their refresh tokens are deleted 30 days after they ended, not earlier. */
@IntegrationTest
class SessionPurgeIT {

    @Autowired
    SessionPurgeService purge;

    @Autowired
    MockMvc mvc;

    @Autowired
    JsonMapper json;

    @Autowired
    com.bakeflow.auth.infrastructure.persistence.StaffUserRepository staffUsers;

    @Autowired
    com.bakeflow.auth.infrastructure.persistence.RoleRepository roles;

    @Autowired
    PasswordEncoder encoder;

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void sessionsEndedMoreThan30DaysAgoAreDeletedWithTheirTokens() throws Exception {
        OrganizationApi api = new OrganizationApi(mvc, json, staffUsers, roles, encoder, jdbc);
        var staff = api.staff("BRANCH_STAFF", 1L);
        long[] sessions = new long[4];
        for (int i = 0; i < 4; i++) {
            api.login(staff);
            sessions[i] = jdbc.queryForObject(
                    "SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, staff.getId());
        }
        // 0: expired 31 days ago; 1: revoked 31 days ago (expiry later); 2: expired 29 days ago; 3: active
        jdbc.update(
                "UPDATE staff_session SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 31 DAY WHERE id = ?", sessions[0]);
        jdbc.update(
                "UPDATE staff_session SET revoked_at = UTC_TIMESTAMP(6) - INTERVAL 31 DAY,"
                        + " revoked_reason = 'LOGOUT' WHERE id = ?",
                sessions[1]);
        jdbc.update(
                "UPDATE staff_session SET expires_at = UTC_TIMESTAMP(6) - INTERVAL 29 DAY WHERE id = ?", sessions[2]);

        assertThat(purge.purge()).isGreaterThanOrEqualTo(2);

        assertThat(exists(sessions[0])).isFalse();
        assertThat(exists(sessions[1])).isFalse();
        assertThat(exists(sessions[2])).as("only 29 days").isTrue();
        assertThat(exists(sessions[3])).isTrue();
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM staff_refresh_token WHERE staff_session_id IN (?, ?)",
                        Integer.class,
                        sessions[0],
                        sessions[1]))
                .isZero();
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM staff_refresh_token WHERE staff_session_id = ?",
                        Integer.class,
                        sessions[3]))
                .isPositive();
    }

    private boolean exists(long sessionId) {
        return jdbc.queryForObject("SELECT COUNT(*) FROM staff_session WHERE id = ?", Integer.class, sessionId) == 1;
    }
}
