package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.AuthPermissions;
import com.bakeflow.auth.AuthenticatedStaff;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.springframework.core.convert.converter.Converter;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.stereotype.Component;

/**
 * Turns a validated access token into a {@link StaffAuthenticationToken}. Authorities are {@code ROLE_<role>} plus the
 * role's permissions from {@link RolePermissionCache}, or only the two "own" permissions while a password change is
 * required (ADR-036, ADR-039). No database query per request.
 */
@Component
public class StaffJwtAuthenticationConverter implements Converter<Jwt, AbstractAuthenticationToken> {

    static final Set<String> PASSWORD_CHANGE_ONLY =
            Set.of(AuthPermissions.AUTH_PROFILE_VIEW_OWN, AuthPermissions.AUTH_PASSWORD_CHANGE_OWN);

    private final RolePermissionCache permissions;

    public StaffJwtAuthenticationConverter(RolePermissionCache permissions) {
        this.permissions = permissions;
    }

    @Override
    public AbstractAuthenticationToken convert(Jwt jwt) {
        String role = jwt.getClaimAsString(JwtConfig.CLAIM_ROLE);
        if (role == null) {
            throw new InvalidBearerTokenException("Access token has no role");
        }
        Set<String> rolePermissions = permissions
                .permissionsOf(role)
                .orElseThrow(() -> new InvalidBearerTokenException("Access token has an unknown role"));
        AuthenticatedStaff staff = new AuthenticatedStaff(
                parseLong(jwt.getSubject(), "sub"),
                jwt.hasClaim(JwtConfig.CLAIM_ORGANIZATION) ? longClaim(jwt, JwtConfig.CLAIM_ORGANIZATION) : null,
                role,
                longClaim(jwt, JwtConfig.CLAIM_SESSION),
                Boolean.TRUE.equals(jwt.getClaimAsBoolean(JwtConfig.CLAIM_PASSWORD_CHANGE_REQUIRED)));

        Set<String> granted = staff.passwordChangeRequired() ? PASSWORD_CHANGE_ONLY : rolePermissions;
        List<GrantedAuthority> authorities = new ArrayList<>();
        authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        granted.forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
        return new StaffAuthenticationToken(staff, jwt, authorities);
    }

    private static long longClaim(Jwt jwt, String name) {
        Object value = jwt.getClaim(name);
        if (value instanceof Number number) {
            return number.longValue();
        }
        throw new InvalidBearerTokenException("Access token claim '" + name + "' is missing or not a number");
    }

    private static long parseLong(String value, String name) {
        try {
            return Long.parseLong(value);
        } catch (NumberFormatException | NullPointerException e) {
            throw new InvalidBearerTokenException("Access token claim '" + name + "' is not a number");
        }
    }
}
