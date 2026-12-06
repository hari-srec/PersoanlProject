package com.bakeflow.shared.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

/**
 * TEMPORARY security configuration for Phase 2 (until module 3.1 adds JWT authentication, ADR-023/024).
 *
 * <ul>
 *   <li>Stateless: no HTTP session, no login form, no HTTP Basic.
 *   <li>Only health, OpenAPI/Swagger and {@code /api/v1/system/**} are public; <b>everything else is denied</b>.
 *   <li>CSRF is disabled because there are no cookies or sessions yet. Module 3.1 must revisit this when the
 *       refresh-token cookie is introduced (ADR-024).
 * </ul>
 *
 * Tracked in technical-debt.md.
 */
@Configuration
public class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, ProblemDetailsSecurityHandler problemHandler)
            throws Exception {
        return http.csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth.requestMatchers(
                                HttpMethod.GET, "/actuator/health", "/actuator/health/**")
                        .permitAll()
                        .requestMatchers("/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**")
                        .permitAll()
                        .requestMatchers("/api/v1/system/**")
                        .permitAll()
                        .requestMatchers("/error")
                        .permitAll()
                        .anyRequest()
                        .denyAll())
                .exceptionHandling(
                        ex -> ex.authenticationEntryPoint(problemHandler).accessDeniedHandler(problemHandler))
                .build();
    }

    /**
     * TEMPORARY: an empty user store stops Spring Boot from creating a default user with a generated password.
     * Module 3.1 replaces this with real staff and customer authentication.
     */
    @Bean
    UserDetailsService noUsers() {
        return new InMemoryUserDetailsManager();
    }
}
