package com.bakeflow.shared.db;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

/** Self-test of the rule used by CheckConstraintCaseSensitivityIT, with clauses in MySQL's stored format. */
class CheckConstraintCaseRuleTest {

    @ParameterizedTest
    @ValueSource(
            strings = {
                "regexp_like(`code`,_utf8mb4\\'^[A-Z]{3}$\\',_utf8mb4\\'c\\')",
                "((`revoked_reason` is null) or regexp_like(`revoked_reason`,_utf8mb4'^(LOGOUT|ADMIN_REVOKED)$',_utf8mb4'c'))",
                "regexp_like(`x`,_utf8mb4'^a$',_utf8mb4'ic')",
                "(`failed_login_count` >= 0)",
                "((`revoked_at` is null) = (`revoked_reason` is null))",
                "(left(`gstin`,2) = `state_code`)",
                "(`day_of_week` between 1 and 7)",
                "(`day_of_week` in (1,2,3))",
                "regexp_like(`x`,_utf8mb4'^(a|b)$ regexp in (',_utf8mb4'c')"
            })
    void acceptsCaseSensitiveOrNonStringChecks(String clause) {
        assertThat(CheckConstraintCaseRule.problems(clause)).isEmpty();
    }

    @Test
    void flagsInListWithStringLiterals() {
        assertThat(CheckConstraintCaseRule.problems(
                        "(`scope` in (_utf8mb4\\'SYSTEM\\',_utf8mb4\\'ORGANIZATION\\',_utf8mb4\\'BRANCH\\'))"))
                .containsExactly("IN (...) with string literals is case-insensitive");
        assertThat(CheckConstraintCaseRule.problems("(`scope` IN ('SYSTEM'))")).hasSize(1);
    }

    @Test
    void flagsEqualityAgainstStringLiteral() {
        assertThat(CheckConstraintCaseRule.problems("((`policy` = _utf8mb4'PARTIAL_REFUND') = (`p` is not null))"))
                .containsExactly("= / <> against a string literal is case-insensitive");
        assertThat(CheckConstraintCaseRule.problems("(_utf8mb4'X' <> `policy`)"))
                .hasSize(1);
    }

    @Test
    void flagsLikeAndRegexpOperators() {
        assertThat(CheckConstraintCaseRule.problems("(`code` like _utf8mb4'A%')"))
                .containsExactly("LIKE is case-insensitive");
        assertThat(CheckConstraintCaseRule.problems("(`action` regexp _utf8mb4'^[A-Z]+$')"))
                .containsExactly("REGEXP / RLIKE operator is case-insensitive");
        assertThat(CheckConstraintCaseRule.problems("(`action` rlike '^[A-Z]+$')"))
                .hasSize(1);
    }

    @Test
    void flagsRegexpLikeWithoutCaseSensitiveMatchType() {
        String expected = "REGEXP_LIKE without match type 'c' is case-insensitive";
        assertThat(CheckConstraintCaseRule.problems("regexp_like(`code`,_utf8mb4'^[A-Z]{3}$')"))
                .containsExactly(expected);
        assertThat(CheckConstraintCaseRule.problems("regexp_like(`code`,_utf8mb4'^[A-Z]{3}$',_utf8mb4'i')"))
                .containsExactly(expected);
        assertThat(CheckConstraintCaseRule.problems("regexp_like(`code`,_utf8mb4'^[A-Z]{3}$',_utf8mb4'ci')"))
                .as("rightmost of c/i wins")
                .containsExactly(expected);
        assertThat(CheckConstraintCaseRule.problems(
                        "(regexp_like(`a`,_utf8mb4'^x$',_utf8mb4'c') and regexp_like(`b`,_utf8mb4'^y$'))"))
                .containsExactly(expected);
    }
}
