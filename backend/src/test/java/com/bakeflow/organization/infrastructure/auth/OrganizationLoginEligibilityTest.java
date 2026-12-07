package com.bakeflow.organization.infrastructure.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.bakeflow.organization.domain.Gstin;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.PostalAddress;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class OrganizationLoginEligibilityTest {

    private final OrganizationRepository organizations = mock(OrganizationRepository.class);
    private final OrganizationLoginEligibility eligibility = new OrganizationLoginEligibility(organizations);

    private static Organization organization() {
        return Organization.create(
                "L",
                "D",
                Gstin.of("33AABCC1234D1ZI"),
                new PostalAddress("1 Street", null, "Chennai", "600001"),
                "+914400000001",
                "a@b.test");
    }

    @Test
    void superAdminWithoutOrganizationIsAlwaysEligible() {
        assertThat(eligibility.refusalReason(null)).isEmpty();
        verifyNoInteractions(organizations);
    }

    @Test
    void activeOrganizationIsEligibleInactiveOrMissingIsNot() {
        Organization active = organization();
        Organization inactive = organization();
        inactive.deactivate();
        when(organizations.findById(1L)).thenReturn(Optional.of(active));
        when(organizations.findById(2L)).thenReturn(Optional.of(inactive));
        when(organizations.findById(3L)).thenReturn(Optional.empty());

        assertThat(eligibility.refusalReason(1L)).isEmpty();
        assertThat(eligibility.refusalReason(2L)).contains("ORGANIZATION_INACTIVE");
        assertThat(eligibility.refusalReason(3L)).contains("ORGANIZATION_INACTIVE");
    }
}
