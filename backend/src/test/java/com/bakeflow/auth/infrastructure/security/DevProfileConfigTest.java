package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.domain.PasswordPolicy;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

/**
 * The dev defaults in application-dev.yml must themselves be valid, or {@code spring-boot:run -Dspring-boot.run
 * .profiles=dev} would fail on a fresh clone; and application.yml must carry no secret defaults.
 */
class DevProfileConfigTest {

    @Test
    void devBootstrapPasswordPassesThePolicyAndDevSecretIsLongEnough() {
        Properties dev = load("application-dev.yml");

        String password = defaultOf(dev.getProperty("bakeflow.auth.bootstrap.password"));
        String username = defaultOf(dev.getProperty("bakeflow.auth.bootstrap.username"));
        String secret = defaultOf(dev.getProperty("bakeflow.auth.jwt.secret"));

        List<String> blockedWords = List.of(load("application.yml")
                .getProperty("bakeflow.auth.password.blocked-words")
                .split(","));
        assertThat(blockedWords).contains("bread", "admin");
        PasswordPolicy policy = new PasswordPolicy(12, CommonPasswordList.load(), blockedWords);
        assertThat(policy.check(password, username, null)).isEmpty();
        new AuthProperties.Jwt(secret, "bakeflow", "bakeflow-api"); // throws if shorter than 32 bytes
        assertThat(dev.getProperty("bakeflow.auth.refresh-cookie.secure")).isEqualTo("false");
    }

    @Test
    void sharedConfigurationHasNoSecretDefaults() {
        Properties shared = load("application.yml");
        assertThat(shared.getProperty("bakeflow.auth.jwt.secret")).isEqualTo("${BAKEFLOW_AUTH_JWT_SECRET:}");
        assertThat(shared.getProperty("bakeflow.auth.bootstrap.password"))
                .isEqualTo("${BAKEFLOW_BOOTSTRAP_ADMIN_PASSWORD:}");
        assertThat(shared.getProperty("bakeflow.auth.refresh-cookie.secure")).isEqualTo("true");
    }

    private static Properties load(String resource) {
        YamlPropertiesFactoryBean yaml = new YamlPropertiesFactoryBean();
        yaml.setResources(new ClassPathResource(resource));
        Properties properties = yaml.getObject();
        assertThat(properties).isNotNull();
        return properties;
    }

    /** "${NAME:default}" -> "default". */
    private static String defaultOf(String placeholder) {
        assertThat(placeholder).startsWith("${").endsWith("}").contains(":");
        return placeholder.substring(placeholder.indexOf(':') + 1, placeholder.length() - 1);
    }
}
