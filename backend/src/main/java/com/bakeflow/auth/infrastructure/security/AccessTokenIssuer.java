package com.bakeflow.auth.infrastructure.security;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** Signs staff access tokens (authentication-and-authorization.md §2). No personal data goes into the token. */
@Component
public class AccessTokenIssuer {

    private final JwtEncoder encoder;
    private final AuthProperties properties;
    private final Clock clock;

    public AccessTokenIssuer(JwtEncoder encoder, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.properties = properties;
        this.clock = clock;
    }

    public record IssuedAccessToken(String token, Instant expiresAt, long expiresInSeconds) {}

    public IssuedAccessToken issue(
            long staffUserId,
            @Nullable Long organizationId,
            String roleCode,
            long sessionId,
            boolean passwordChangeRequired) {
        Instant now = clock.instant();
        Instant expiresAt = now.plus(properties.accessTokenTtl());
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(properties.jwt().issuer())
                .audience(List.of(properties.jwt().audience()))
                .subject(Long.toString(staffUserId))
                .issuedAt(now)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim(JwtConfig.CLAIM_PRINCIPAL_TYPE, JwtConfig.PRINCIPAL_TYPE_STAFF)
                .claim(JwtConfig.CLAIM_ROLE, roleCode)
                .claim(JwtConfig.CLAIM_SESSION, sessionId);
        if (organizationId != null) {
            claims.claim(JwtConfig.CLAIM_ORGANIZATION, organizationId);
        }
        if (passwordChangeRequired) {
            claims.claim(JwtConfig.CLAIM_PASSWORD_CHANGE_REQUIRED, true);
        }
        JwsHeader header =
                JwsHeader.with(MacAlgorithm.HS256).type(JwtConfig.TOKEN_TYPE).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims.build()))
                .getTokenValue();
        return new IssuedAccessToken(
                token, expiresAt, properties.accessTokenTtl().toSeconds());
    }
}
