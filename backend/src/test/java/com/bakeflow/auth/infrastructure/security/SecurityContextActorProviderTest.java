package com.bakeflow.auth.infrastructure.security;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.shared.security.CurrentActor;
import java.util.List;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class SecurityContextActorProviderTest {

    private final SecurityContextActorProvider provider = new SecurityContextActorProvider();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void authenticatedStaffBecomesStaffActorWithRole() {
        Jwt jwt = Jwt.withTokenValue("t").header("alg", "HS256").subject("12").build();
        SecurityContextHolder.getContext()
                .setAuthentication(new StaffAuthenticationToken(
                        new AuthenticatedStaff(12, 1L, "BRANCH_MANAGER", 345, false), jwt, List.of()));

        assertThat(provider.currentActor()).isEqualTo(CurrentActor.staff(12, "BRANCH_MANAGER"));
    }

    @Test
    void noAuthenticationOrAnotherPrincipalTypeMeansSystem() {
        assertThat(provider.currentActor()).isEqualTo(CurrentActor.SYSTEM);

        SecurityContextHolder.getContext()
                .setAuthentication(UsernamePasswordAuthenticationToken.authenticated("someone", null, List.of()));
        assertThat(provider.currentActor()).isEqualTo(CurrentActor.SYSTEM);
    }
}
