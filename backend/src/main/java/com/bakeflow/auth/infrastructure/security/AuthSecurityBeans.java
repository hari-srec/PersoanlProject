package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.domain.LockoutPolicy;
import com.bakeflow.auth.domain.PasswordPolicy;
import java.security.SecureRandom;
import java.util.Map;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.DelegatingPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/** Password hashing and policy beans (ADR-039) and the typed auth properties. */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AuthProperties.class)
public class AuthSecurityBeans {

    /** BCrypt cost factor (NFR-13: at least 12). */
    public static final int BCRYPT_STRENGTH = 12;

    /**
     * Stores hashes as {@code {bcrypt}$2a$12$…}. The {@code {id}} prefix lets a future algorithm (for example Argon2)
     * be added as the new default while old hashes still verify.
     */
    @Bean
    PasswordEncoder passwordEncoder() {
        String defaultId = "bcrypt";
        Map<String, PasswordEncoder> encoders = Map.of(defaultId, new BCryptPasswordEncoder(BCRYPT_STRENGTH));
        return new DelegatingPasswordEncoder(defaultId, encoders);
    }

    @Bean
    LockoutPolicy lockoutPolicy(AuthProperties properties) {
        AuthProperties.Lockout lockout = properties.lockout();
        return new LockoutPolicy(lockout.maxFailures(), lockout.window(), lockout.duration());
    }

    /** ADR-051: EFF words + SecureRandom. */
    @Bean
    TemporaryPasswordGenerator temporaryPasswordGenerator() {
        return new TemporaryPasswordGenerator(EffWordList.load(), new SecureRandom());
    }

    @Bean
    PasswordPolicy passwordPolicy(AuthProperties properties) {
        return new PasswordPolicy(
                properties.password().minLength(),
                CommonPasswordList.load(),
                properties.password().blockedWords());
    }
}
