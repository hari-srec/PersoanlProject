package com.bakeflow.organization.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;

class OrganizationTest {

    private static final PostalAddress ADDRESS = new PostalAddress("45 Mount Road", "Floor 2", "Chennai", "600002");

    private static Organization organization() {
        return Organization.create(
                " Chennai Delights Private Limited ",
                "Chennai Delights Bakery",
                Gstin.of("33AABCC1234D1ZI"),
                ADDRESS,
                "+914423456789",
                " Accounts@ChennaiDelights.example ");
    }

    @Test
    void createsActiveTamilNaduOrganization() {
        Organization organization = organization();

        assertThat(organization.getLegalName()).isEqualTo("Chennai Delights Private Limited");
        assertThat(organization.getGstin().value()).isEqualTo("33AABCC1234D1ZI");
        assertThat(organization.getStateCode()).isEqualTo("33");
        assertThat(organization.getStateName()).isEqualTo("Tamil Nadu");
        assertThat(organization.getEmail()).isEqualTo("accounts@chennaidelights.example");
        assertThat(organization.getAddress().line2()).isEqualTo("Floor 2");
        assertThat(organization.isActive()).isTrue();
    }

    @Test
    void rejectsInvalidFields() {
        Gstin gstin = Gstin.of("33AABCC1234D1ZI");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Organization.create("", "D", gstin, ADDRESS, "+914423456789", "a@b.example"))
                .withMessageContaining("legalName");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Organization.create("L", "D", gstin, ADDRESS, "+91 44 2345", "a@b.example"))
                .withMessageContaining("phone");
        assertThatIllegalArgumentException()
                .isThrownBy(() -> Organization.create("L", "D", gstin, ADDRESS, "+914423456789", "not-an-email"))
                .withMessageContaining("email");
    }

    @Test
    void updatesProfileGstinAndStatus() {
        Organization organization = organization();

        organization.updateProfile("New Legal", "New Display", ADDRESS, "+914400000000", "new@example.in");
        organization.changeGstin(Gstin.of("33AAACD5678E1ZS"));
        organization.deactivate();

        assertThat(organization.getDisplayName()).isEqualTo("New Display");
        assertThat(organization.getPhone()).isEqualTo("+914400000000");
        assertThat(organization.getGstin().value()).isEqualTo("33AAACD5678E1ZS");
        assertThat(organization.isActive()).isFalse();
        organization.reactivate();
        assertThat(organization.isActive()).isTrue();
    }

    @Test
    void errorCodesArePrefixed() {
        assertThat(OrganizationErrorCode.BRANCH_INACTIVE.code()).isEqualTo("ORGANIZATION_BRANCH_INACTIVE");
        assertThat(OrganizationErrorCode.BRANCH_INACTIVE.status().value()).isEqualTo(409);
        assertThat(OrganizationErrorCode.INACTIVE.status().value()).isEqualTo(403);
        assertThat(OrganizationErrorCode.LAST_ORG_ADMIN.status().value()).isEqualTo(422);
        assertThat(OrganizationErrorCode.GSTIN_TAKEN.title()).isNotBlank();
    }
}
