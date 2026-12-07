package com.bakeflow.support;

import com.bakeflow.auth.AuthPermissions;
import com.bakeflow.auth.infrastructure.security.AccessTokenIssuer;
import com.bakeflow.auth.infrastructure.security.AllowedOriginVerifier;
import com.bakeflow.auth.infrastructure.security.AuthProperties;
import com.bakeflow.auth.infrastructure.security.JwtConfig;
import com.bakeflow.auth.infrastructure.security.RolePermissionCache;
import com.bakeflow.auth.infrastructure.security.SecurityConfig;
import com.bakeflow.auth.infrastructure.security.SecurityContextActorProvider;
import com.bakeflow.auth.infrastructure.security.StaffJwtAuthenticationConverter;
import com.bakeflow.shared.config.JacksonConfig;
import com.bakeflow.shared.security.ProblemDetailsSecurityHandler;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;

/**
 * Beans a {@code @WebMvcTest} slice needs so requests behave like the real app: the real security configuration and
 * JWT handling, Problem Details security handler, JSON conventions, a fixed clock (used both to issue and to validate
 * tokens) and fixed role grants (no database in web tests).
 */
@TestConfiguration(proxyBeanMethods = false)
@Import({
    SecurityConfig.class,
    JwtConfig.class,
    AccessTokenIssuer.class,
    AllowedOriginVerifier.class,
    StaffJwtAuthenticationConverter.class,
    SecurityContextActorProvider.class,
    ProblemDetailsSecurityHandler.class,
    JacksonConfig.class
})
public class WebLayerTestConfig {

    public static final Instant FIXED_NOW = Instant.parse("2026-12-06T10:00:00Z");
    public static final String TEST_SECRET = "//Epz/gQsqE57vABlYaCgcV0oFQ22i4MyM+XAMNGOA1FgszXmeKX4lr0Z5Moe76Y";

    /** A permission used only by test controllers; granted to BRANCH_MANAGER in web tests. */
    public static final String TEST_PERMISSION = "TEST_PERMISSION";

    @Bean
    Clock clock() {
        return Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
    }

    @Bean
    AuthProperties authProperties() {
        return testAuthProperties(TEST_SECRET);
    }

    @Bean
    RolePermissionCache rolePermissionCache() {
        Set<String> own = Set.of(AuthPermissions.AUTH_PROFILE_VIEW_OWN, AuthPermissions.AUTH_PASSWORD_CHANGE_OWN);
        return RolePermissionCache.of(Map.of(
                "BRANCH_STAFF",
                own,
                "BRANCH_MANAGER",
                Set.of(
                        AuthPermissions.AUTH_PROFILE_VIEW_OWN,
                        AuthPermissions.AUTH_PASSWORD_CHANGE_OWN,
                        TEST_PERMISSION)));
    }

    public static AuthProperties testAuthProperties(String secret) {
        return new AuthProperties(
                new AuthProperties.Jwt(secret, "bakeflow", "bakeflow-api"),
                Duration.ofMinutes(15),
                Duration.ofHours(12),
                new AuthProperties.RefreshCookie("bakeflow_staff_refresh", true),
                List.of("http://localhost:5173"),
                new AuthProperties.Lockout(5, Duration.ofMinutes(15), Duration.ofMinutes(15)),
                new AuthProperties.Password(12, List.of("bakery")),
                new AuthProperties.Bootstrap(false, null, null, "Platform administrator"));
    }
}
