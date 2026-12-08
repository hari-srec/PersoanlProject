package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.shared.security.ProblemDetailsSecurityHandler;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.annotation.AnnotationTemplateExpressionDefaults;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

/**
 * The real security configuration (replaces the Phase 2 temporary one, TD-01; ADR-042).
 *
 * <ul>
 *   <li>URL rules decide only public vs authenticated. Everything not listed needs a valid staff access token.
 *   <li>Method security ({@code @RequiresPermission}, {@code @AuthenticatedOnly}) decides which permission.
 *   <li>Stateless; no HTTP Basic, form login, logout filter or session cookie; CSRF tokens off by decision
 *       (ADR-038: bearer tokens everywhere, cookie endpoints protected by SameSite=Strict and an Origin check).
 * </ul>
 */
@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {

    @Bean
    SecurityFilterChain apiSecurityFilterChain(
            HttpSecurity http,
            ProblemDetailsSecurityHandler problemHandler,
            StaffJwtAuthenticationConverter tokenConverter,
            AllowedOriginVerifier originVerifier)
            throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .requestCache(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                HttpMethod.POST,
                                "/api/v1/auth/staff/login",
                                "/api/v1/auth/staff/refresh",
                                "/api/v1/auth/staff/logout")
                        .permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/system/**", "/actuator/health", "/actuator/health/**")
                        .permitAll()
                        // product photos by random key (ADR-059)
                        .requestMatchers(HttpMethod.GET, "/api/v1/product-images/*")
                        .permitAll()
                        // OpenAPI and Swagger UI stay public until Phase 5 (TD-05)
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        .anyRequest()
                        .authenticated())
                .oauth2ResourceServer(oauth -> oauth.bearerTokenResolver(bearerTokenResolver())
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(tokenConverter))
                        .authenticationEntryPoint(problemHandler)
                        .accessDeniedHandler(problemHandler))
                .exceptionHandling(
                        ex -> ex.authenticationEntryPoint(problemHandler).accessDeniedHandler(problemHandler))
                .addFilterBefore(
                        new AuthOriginFilter(originVerifier, problemHandler), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new StaffMdcFilter(), BearerTokenAuthenticationFilter.class)
                .addFilterAfter(new PasswordChangeRequiredFilter(problemHandler), StaffMdcFilter.class)
                .build();
    }

    /**
     * Ignores the {@code Authorization} header on login, refresh and logout: these are public, and an expired access
     * token sent along (for example by the SPA's interceptor) must not turn a refresh into a 401.
     */
    static BearerTokenResolver bearerTokenResolver() {
        DefaultBearerTokenResolver standard = new DefaultBearerTokenResolver();
        return request ->
                AuthOriginFilter.PROTECTED_PATHS.contains(request.getRequestURI()) ? null : standard.resolve(request);
    }

    /** Lets {@code @RequiresPermission("X")} expand to {@code @PreAuthorize("hasAuthority('X')")}. */
    @Bean
    static AnnotationTemplateExpressionDefaults annotationTemplateExpressionDefaults() {
        return new AnnotationTemplateExpressionDefaults();
    }
}
