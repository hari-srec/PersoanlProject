package com.bakeflow.shared.db;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

/**
 * Every CHECK constraint in the migrated schema (production and test migrations) compares strings case-sensitively
 * (TD-20). Reads the constraints MySQL actually stores, so it covers every migration, including future ones, without
 * parsing SQL files.
 */
@IntegrationTest
class CheckConstraintCaseSensitivityIT {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void everyCheckConstraintComparesStringsCaseSensitively() {
        List<Map<String, Object>> checks = jdbc.queryForList("SELECT tc.TABLE_NAME AS table_name,"
                + " cc.CONSTRAINT_NAME AS constraint_name, cc.CHECK_CLAUSE AS check_clause"
                + " FROM information_schema.CHECK_CONSTRAINTS cc JOIN information_schema.TABLE_CONSTRAINTS tc"
                + " ON tc.CONSTRAINT_SCHEMA = cc.CONSTRAINT_SCHEMA AND tc.CONSTRAINT_NAME = cc.CONSTRAINT_NAME"
                + " AND tc.CONSTRAINT_TYPE = 'CHECK' WHERE cc.CONSTRAINT_SCHEMA = DATABASE()");

        List<String> violations = new ArrayList<>();
        for (Map<String, Object> check : checks) {
            String clause = String.valueOf(check.get("check_clause"));
            CheckConstraintCaseRule.problems(clause)
                    .forEach(problem -> violations.add(check.get("table_name") + "." + check.get("constraint_name")
                            + ": " + problem + " – use REGEXP_LIKE(col, '^…$', 'c') – " + clause));
        }

        assertThat(checks).as("check constraints found").hasSizeGreaterThan(20);
        assertThat(violations).isEmpty();
    }

    /** Proves the rule understands the clause format MySQL really stores (not only hand-written samples). */
    @Test
    void ruleDetectsCaseInsensitiveChecksAsStoredByMySql() {
        jdbc.execute("CREATE TABLE case_rule_probe (v VARCHAR(20) NOT NULL,"
                + " CONSTRAINT ck_probe_in CHECK (v IN ('A', 'B')),"
                + " CONSTRAINT ck_probe_eq CHECK (v <> 'X'),"
                + " CONSTRAINT ck_probe_like CHECK (v NOT LIKE 'Z%'),"
                + " CONSTRAINT ck_probe_regexp CHECK (v REGEXP '^[A-Z]+$'),"
                + " CONSTRAINT ck_probe_regexp_like CHECK (REGEXP_LIKE(v, '^[A-Z]+$')),"
                + " CONSTRAINT ck_probe_ok CHECK (REGEXP_LIKE(v, '^(A|B)$', 'c')))");
        try {
            Map<String, List<String>> problems = new java.util.TreeMap<>();
            jdbc.query(
                    "SELECT CONSTRAINT_NAME, CHECK_CLAUSE FROM information_schema.CHECK_CONSTRAINTS"
                            + " WHERE CONSTRAINT_SCHEMA = DATABASE() AND CONSTRAINT_NAME LIKE 'ck_probe_%'",
                    rs -> {
                        problems.put(rs.getString(1), CheckConstraintCaseRule.problems(rs.getString(2)));
                    });

            assertThat(problems).hasSize(6);
            assertThat(problems.get("ck_probe_ok")).isEmpty();
            assertThat(problems).allSatisfy((name, found) -> {
                if (!"ck_probe_ok".equals(name)) {
                    assertThat(found).as(name).isNotEmpty();
                }
            });
        } finally {
            jdbc.execute("DROP TABLE case_rule_probe");
        }
    }
}
