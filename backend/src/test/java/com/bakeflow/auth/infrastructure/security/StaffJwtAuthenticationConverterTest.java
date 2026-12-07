package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.auth.AuthenticatedStaff;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;

class StaffJwtAuthenticationConverterTest {

    private final StaffJwtAuthenticationConverter converter =
            new StaffJwtAuthenticationConverter(RolePermissionCache.of(Map.of(
                    "BRANCH_MANAGER",
                    Set.of("AUTH_PROFILE_VIEW_OWN", "AUTH_PASSWORD_CHANGE_OWN", "INVENTORY_ADJUSTMENT_APPROVE"))));

    private static Jwt.Builder jwt() {
        return Jwt.withTokenValue("t")
                .header("alg", "HS256")
                .subject("12")
                .issuedAt(Instant.parse("2026-12-07T09:00:00Z"))
                .expiresAt(Instant.parse("2026-12-07T09:15:00Z"))
                .claim("role", "BRANCH_MANAGER")
                .claim("org", 1L)
                .claim("sid", 345L);
    }

    private static Set<String> authorities(AbstractAuthenticationToken token) {
        return token.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .collect(java.util.stream.Collectors.toSet());
    }

    @Test
    void buildsPrincipalAndAuthoritiesFromTheRole() {
        AbstractAuthenticationToken token = converter.convert(jwt().build());

        assertThat(token.getPrincipal()).isEqualTo(new AuthenticatedStaff(12, 1L, "BRANCH_MANAGER", 345, false));
        assertThat(token.isAuthenticated()).isTrue();
        assertThat(token.getName()).isEqualTo("STAFF:12");
        assertThat(authorities(token))
                .containsExactlyInAnyOrder(
                        "ROLE_BRANCH_MANAGER",
                        "AUTH_PROFILE_VIEW_OWN",
                        "AUTH_PASSWORD_CHANGE_OWN",
                        "INVENTORY_ADJUSTMENT_APPROVE");
    }

    @Test
    void passwordChangeRequiredGrantsOnlyTheOwnPermissions() {
        AbstractAuthenticationToken token =
                converter.convert(jwt().claim("pcr", true).build());
        assertThat(authorities(token))
                .containsExactlyInAnyOrder("ROLE_BRANCH_MANAGER", "AUTH_PROFILE_VIEW_OWN", "AUTH_PASSWORD_CHANGE_OWN");
        assertThat(((AuthenticatedStaff) token.getPrincipal()).passwordChangeRequired())
                .isTrue();
    }

    @Test
    void organizationIsOptional() {
        Jwt withoutOrg = Jwt.withTokenValue("t")
                .header("alg", "HS256")
                .subject("1")
                .claim("role", "BRANCH_MANAGER")
                .claim("sid", 9L)
                .build();
        assertThat(((AuthenticatedStaff) converter.convert(withoutOrg).getPrincipal()).organizationId())
                .isNull();
    }

    @Test
    void unknownOrMissingRoleAndBadNumbersAreRejected() {
        assertThatThrownBy(
                        () -> converter.convert(jwt().claim("role", "CUSTOMER").build()))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() ->
                        converter.convert(jwt().claims(c -> c.remove("role")).build()))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() -> converter.convert(jwt().subject("abc").build()))
                .isInstanceOf(InvalidBearerTokenException.class);
        assertThatThrownBy(() ->
                        converter.convert(jwt().claims(c -> c.remove("sid")).build()))
                .isInstanceOf(InvalidBearerTokenException.class);
    }
}
