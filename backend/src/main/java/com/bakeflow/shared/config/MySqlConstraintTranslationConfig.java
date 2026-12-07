package com.bakeflow.shared.config;

import java.sql.SQLException;
import org.jspecify.annotations.Nullable;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.AbstractFallbackSQLExceptionTranslator;
import org.springframework.jdbc.support.SQLExceptionSubclassTranslator;

/**
 * MySQL reports a violated CHECK constraint as error 3819 with the generic SQL state {@code HY000}, which Spring's
 * default JDBC translation does not classify, so it would surface as an uncategorized exception (HTTP 500). This
 * maps 3819 to {@link DataIntegrityViolationException} and 1062 (duplicate key) to {@link DuplicateKeyException}; the
 * {@code GlobalExceptionHandler} answers both with {@code 409 SHARED_DATA_CONFLICT} (owner decision 07-Dec-2026).
 *
 * <p>Applied to every {@link JdbcTemplate} bean. Since Spring Framework 6, JdbcTemplate uses
 * {@link SQLExceptionSubclassTranslator} unless a {@code sql-error-codes.xml} is on the classpath root, so the
 * translator is installed directly, with Spring's default as the fallback. The JPA path needs nothing: Hibernate's
 * MySQL dialect already maps both codes to constraint violations, which Spring turns into
 * {@code DataIntegrityViolationException} (proved by {@code DataConflictIT}).
 */
@Configuration(proxyBeanMethods = false)
public class MySqlConstraintTranslationConfig {

    static final int MYSQL_DUPLICATE_KEY = 1062;
    static final int MYSQL_CHECK_CONSTRAINT_VIOLATED = 3819;

    @Bean
    static BeanPostProcessor mySqlConstraintTranslationPostProcessor() {
        return new BeanPostProcessor() {
            @Override
            public Object postProcessAfterInitialization(Object bean, String beanName) {
                if (bean instanceof JdbcTemplate jdbcTemplate) {
                    jdbcTemplate.setExceptionTranslator(new MySqlConstraintTranslator());
                }
                return bean;
            }
        };
    }

    /** Handles 1062 and 3819; everything else goes to Spring's standard {@link SQLExceptionSubclassTranslator}. */
    static class MySqlConstraintTranslator extends AbstractFallbackSQLExceptionTranslator {

        MySqlConstraintTranslator() {
            setFallbackTranslator(new SQLExceptionSubclassTranslator());
        }

        @Override
        protected @Nullable DataAccessException doTranslate(String task, @Nullable String sql, SQLException ex) {
            return switch (ex.getErrorCode()) {
                case MYSQL_DUPLICATE_KEY -> new DuplicateKeyException(buildMessage(task, sql, ex), ex);
                case MYSQL_CHECK_CONSTRAINT_VIOLATED ->
                    new DataIntegrityViolationException(buildMessage(task, sql, ex), ex);
                default -> null;
            };
        }
    }
}
