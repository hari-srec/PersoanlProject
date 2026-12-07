package com.bakeflow.shared.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.sql.SQLException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;

class MySqlConstraintTranslationConfigTest {

    private final MySqlConstraintTranslationConfig.MySqlConstraintTranslator translator =
            new MySqlConstraintTranslationConfig.MySqlConstraintTranslator();

    @Test
    void checkConstraintViolationBecomesDataIntegrityViolation() {
        DataAccessException translated = translator.translate(
                "insert", "INSERT …", new SQLException("Check constraint 'ck_x' is violated.", "HY000", 3819));
        assertThat(translated).isExactlyInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void duplicateKeyBecomesDuplicateKeyException() {
        DataAccessException translated =
                translator.translate("insert", "INSERT …", new SQLException("Duplicate entry", "23000", 1062));
        assertThat(translated).isInstanceOf(DuplicateKeyException.class);
    }

    @Test
    void otherErrorsAreLeftToSpringsDefaultTranslation() {
        DataAccessException translated =
                translator.translate("select", "SELECT …", new SQLException("Some other error", "HY000", 1105));
        // Spring's fallback returns null when it has no specific translation; JdbcTemplate then wraps the error in
        // UncategorizedSQLException itself. Either way it must not become a data integrity violation.
        assertThat(translated == null || !(translated instanceof DataIntegrityViolationException))
                .isTrue();
    }

    @Test
    void postProcessorInstallsTheTranslatorOnJdbcTemplates() {
        JdbcTemplate template = new JdbcTemplate();
        MySqlConstraintTranslationConfig.mySqlConstraintTranslationPostProcessor()
                .postProcessAfterInitialization(template, "jdbcTemplate");
        assertThat(template.getExceptionTranslator())
                .isInstanceOf(MySqlConstraintTranslationConfig.MySqlConstraintTranslator.class);
    }
}
