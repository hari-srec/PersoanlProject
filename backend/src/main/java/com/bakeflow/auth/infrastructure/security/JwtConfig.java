package com.bakeflow.auth.infrastructure.security;

import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.proc.DefaultJOSEObjectTypeVerifier;
import com.nimbusds.jose.proc.SecurityContext;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimValidator;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtIssuerValidator;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * HS256 access tokens (ADR-023, amended). Validation is pinned to HS256 and checks the {@code typ} header
 * ({@code at+jwt}, RFC 9068), {@code exp} with at most 30 seconds of clock skew, {@code iss}, {@code aud} and the
 * principal type {@code pt = STAFF}.
 */
@Configuration(proxyBeanMethods = false)
public class JwtConfig {

    public static final String TOKEN_TYPE = "at+jwt";
    public static final String CLAIM_PRINCIPAL_TYPE = "pt";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_ORGANIZATION = "org";
    public static final String CLAIM_SESSION = "sid";
    public static final String CLAIM_PASSWORD_CHANGE_REQUIRED = "pcr";
    public static final String PRINCIPAL_TYPE_STAFF = "STAFF";
    public static final Duration MAX_CLOCK_SKEW = Duration.ofSeconds(30);

    @Bean
    SecretKey accessTokenKey(AuthProperties properties) {
        return new SecretKeySpec(properties.jwt().secretBytes(), "HmacSHA256");
    }

    @Bean
    JwtEncoder accessTokenEncoder(SecretKey accessTokenKey) {
        return NimbusJwtEncoder.withSecretKey(accessTokenKey)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    @Bean
    JwtDecoder accessTokenDecoder(SecretKey accessTokenKey, AuthProperties properties, Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(accessTokenKey)
                .macAlgorithm(MacAlgorithm.HS256) // any other alg, including "none" and HS512, is rejected
                .jwtProcessorCustomizer(processor -> processor.setJWSTypeVerifier(
                        new DefaultJOSEObjectTypeVerifier<SecurityContext>(new JOSEObjectType(TOKEN_TYPE))))
                .build();
        decoder.setJwtValidator(validator(properties, clock));
        return decoder;
    }

    static OAuth2TokenValidator<Jwt> validator(AuthProperties properties, Clock clock) {
        JwtTimestampValidator timestamps = new JwtTimestampValidator(MAX_CLOCK_SKEW);
        timestamps.setClock(clock);
        OAuth2TokenValidator<Jwt> audience = new JwtClaimValidator<List<String>>(
                "aud", aud -> aud != null && aud.contains(properties.jwt().audience()));
        OAuth2TokenValidator<Jwt> principalType =
                new JwtClaimValidator<String>(CLAIM_PRINCIPAL_TYPE, PRINCIPAL_TYPE_STAFF::equals);
        OAuth2TokenValidator<Jwt> expiryPresent = new JwtClaimValidator<Object>("exp", exp -> exp != null);
        return new DelegatingOAuth2TokenValidator<>(
                timestamps,
                expiryPresent,
                new JwtIssuerValidator(properties.jwt().issuer()),
                audience,
                principalType);
    }
}
