package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.domain.PasswordPolicy;
import com.bakeflow.auth.domain.PasswordPolicyViolation;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.security.crypto.password.PasswordEncoder;

class AuthSecurityBeansTest {

    static final String VALID_SECRET = "//Epz/gQsqE57vABlYaCgcV0oFQ22i4MyM+XAMNGOA1FgszXmeKX4lr0Z5Moe76Y";

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(AuthSecurityBeans.class)
            .withPropertyValues(
                    "bakeflow.auth.jwt.secret=" + VALID_SECRET, "bakeflow.auth.allowed-origins=http://localhost:5173");

    @Test
    void passwordEncoderUsesPrefixedBcryptWithCostTwelve() {
        runner.run(context -> {
            PasswordEncoder encoder = context.getBean(PasswordEncoder.class);
            String hash = encoder.encode("warm bread at dawn");

            assertThat(hash).startsWith("{bcrypt}$2a$12$").hasSize(68);
            assertThat(encoder.matches("warm bread at dawn", hash)).isTrue();
            assertThat(encoder.matches("warm bread at dusk", hash)).isFalse();
        });
    }

    @Test
    void passwordPolicyUsesConfiguredMinimumAndBundledCommonList() {
        runner.withPropertyValues("bakeflow.auth.password.min-length=14").run(context -> {
            PasswordPolicy policy = context.getBean(PasswordPolicy.class);
            assertThat(policy.minLength()).isEqualTo(14);
            assertThat(policy.check("thirteen chars", "x1y", null)).isEmpty();
            assertThat(policy.check("unbelievable12", "x1y", null)).isEmpty();
            assertThat(policy.check("Unbelievable", "x1y", null))
                    .contains(PasswordPolicyViolation.TOO_COMMON, PasswordPolicyViolation.TOO_SHORT);
        });
    }

    @Test
    void commonPasswordListHasTenThousandLowerCaseEntries() {
        Set<String> list = CommonPasswordList.load();
        assertThat(list).hasSizeGreaterThan(9_900).contains("password", "123456", "unbelievable");
        assertThat(list).allMatch(p -> p.equals(p.toLowerCase(java.util.Locale.ROOT)));
    }
}
