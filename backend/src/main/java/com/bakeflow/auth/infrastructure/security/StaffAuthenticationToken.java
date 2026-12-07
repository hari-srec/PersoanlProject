package com.bakeflow.auth.infrastructure.security;

import com.bakeflow.auth.AuthenticatedStaff;
import java.util.Collection;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

/** An authenticated staff request: principal {@link AuthenticatedStaff}, credentials the validated JWT. */
public class StaffAuthenticationToken extends AbstractAuthenticationToken {

    private final AuthenticatedStaff staff;
    private final transient Jwt jwt;

    public StaffAuthenticationToken(
            AuthenticatedStaff staff, Jwt jwt, Collection<? extends GrantedAuthority> authorities) {
        super(authorities);
        this.staff = staff;
        this.jwt = jwt;
        setAuthenticated(true);
    }

    @Override
    public AuthenticatedStaff getPrincipal() {
        return staff;
    }

    @Override
    public Jwt getCredentials() {
        return jwt;
    }

    /** {@code STAFF:<id>}; used in logs instead of personal data. */
    @Override
    public String getName() {
        return "STAFF:" + staff.staffUserId();
    }
}
