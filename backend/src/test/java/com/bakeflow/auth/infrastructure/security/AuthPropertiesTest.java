package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.validation.autoconfigure.ValidationAutoConfiguration;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;

class AuthPropertiesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AuthProperties.class)
    static class PropertiesOnly {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(ValidationAutoConfiguration.class))
            .withUserConfiguration(PropertiesOnly.class);

    private static final String VALID = AuthSecurityBeansTest.VALID_SECRET;

    @Test
    void appliesDefaults() {
        runner.withPropertyValues("bakeflow.auth.jwt.secret=" + VALID, "bakeflow.auth.allowed-origins=http://a.test")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    AuthProperties p = context.getBean(AuthProperties.class);
                    assertThat(p.accessTokenTtl()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(p.sessionTtl()).isEqualTo(Duration.ofHours(12));
                    assertThat(p.refreshCookie().secure()).isTrue();
                    assertThat(p.refreshCookie().name()).isEqualTo("bakeflow_staff_refresh");
                    assertThat(p.lockout().maxFailures()).isEqualTo(5);
                    assertThat(p.lockout().window()).isEqualTo(Duration.ofMinutes(15));
                    assertThat(p.password().minLength()).isEqualTo(12);
                    assertThat(p.password().blockedWords()).isEmpty();
                    assertThat(p.bootstrap().enabled()).isTrue();
                    assertThat(p.jwt().issuer()).isEqualTo("bakeflow");
                    assertThat(p.jwt().audience()).isEqualTo("bakeflow-api");
                    assertThat(p.jwt().secretBytes()).hasSizeGreaterThanOrEqualTo(32);
                    assertThat(p.jwt().toString()).doesNotContain(VALID);
                });
    }

    @Test
    void bindsBlockedWordsFromACommaSeparatedList() {
        runner.withPropertyValues(
                        "bakeflow.auth.jwt.secret=" + VALID,
                        "bakeflow.auth.allowed-origins=http://a.test",
                        "bakeflow.auth.password.blocked-words=bakery,bread,velachery")
                .run(context -> assertThat(
                                context.getBean(AuthProperties.class).password().blockedWords())
                        .containsExactly("bakery", "bread", "velachery"));
    }

    @Test
    void missingSecretFailsStartUp() {
        runner.withPropertyValues("bakeflow.auth.allowed-origins=http://a.test")
                .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues("bakeflow.auth.jwt.secret=", "bakeflow.auth.allowed-origins=http://a.test")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void secretShorterThan256BitsFailsStartUp() {
        String thirtyOneBytes = Base64.getEncoder().encodeToString(new byte[31]);
        runner.withPropertyValues(
                        "bakeflow.auth.jwt.secret=" + thirtyOneBytes, "bakeflow.auth.allowed-origins=http://a.test")
                .run(context -> {
                    assertThat(context).hasFailed();
                    assertThat(context.getStartupFailure()).rootCause().hasMessageContaining("at least 32 bytes");
                });
    }

    @Test
    void secretThatIsNotBase64FailsStartUp() {
        runner.withPropertyValues(
                        "bakeflow.auth.jwt.secret=not base64 at all!!", "bakeflow.auth.allowed-origins=http://a.test")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void missingAllowedOriginsFailsStartUp() {
        runner.withPropertyValues("bakeflow.auth.jwt.secret=" + VALID)
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void lifetimesAboveTheNfrLimitsFailStartUp() {
        runner.withPropertyValues(
                        "bakeflow.auth.jwt.secret=" + VALID,
                        "bakeflow.auth.allowed-origins=http://a.test",
                        "bakeflow.auth.access-token-ttl=PT16M")
                .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues(
                        "bakeflow.auth.jwt.secret=" + VALID,
                        "bakeflow.auth.allowed-origins=http://a.test",
                        "bakeflow.auth.session-ttl=P8D")
                .run(context -> assertThat(context).hasFailed());
    }

    @Test
    void insecureCookieIsAllowedOnlyInTheDevProfile() {
        runner.withPropertyValues(
                        "bakeflow.auth.jwt.secret=" + VALID,
                        "bakeflow.auth.allowed-origins=http://a.test",
                        "bakeflow.auth.refresh-cookie.secure=false")
                .run(context -> {
                    AuthProperties p = context.getBean(AuthProperties.class);

                    MockEnvironment prod = new MockEnvironment();
                    assertThatThrownBy(() -> AuthStartupChecks.verify(p, prod))
                            .isInstanceOf(IllegalStateException.class)
                            .hasMessageContaining("only in the dev profile");

                    MockEnvironment test = new MockEnvironment();
                    test.setActiveProfiles("test");
                    assertThatThrownBy(() -> AuthStartupChecks.verify(p, test))
                            .isInstanceOf(IllegalStateException.class);

                    MockEnvironment dev = new MockEnvironment();
                    dev.setActiveProfiles("dev");
                    AuthStartupChecks.verify(p, dev); // no exception
                });
    }
}
