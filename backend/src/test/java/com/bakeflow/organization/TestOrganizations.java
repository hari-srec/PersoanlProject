package com.bakeflow.organization;

import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.Gstin;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationSetting;
import com.bakeflow.organization.domain.PostalAddress;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Creates organizations and branches for integration tests. Organization 1 ("Test Bakery", GSTIN 33AABCC1234D1ZI)
 * is seeded by the test-only migration {@code V202612071301__test_seed_test_organization}; further organizations
 * get random, valid GSTINs.
 */
public final class TestOrganizations {

    /** Organization seeded for every integration test. */
    public static final long TEST_ORGANIZATION_ID = 1L;

    public static final PostalAddress ADDRESS = new PostalAddress("1 Test Street", null, "Chennai", "600001");

    private static final String LETTERS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ";

    private TestOrganizations() {}

    /** A random Tamil Nadu GSTIN with a correct check digit. */
    public static String randomGstin() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        StringBuilder first14 = new StringBuilder("33");
        for (int i = 0; i < 5; i++) {
            first14.append(LETTERS.charAt(random.nextInt(26)));
        }
        first14.append(String.format("%04d", random.nextInt(10_000)));
        first14.append(LETTERS.charAt(random.nextInt(26))).append("1Z");
        return first14.toString() + Gstin.checkCharacter(first14.toString());
    }

    /** A random three-letter branch code. */
    public static String randomBranchCode() {
        ThreadLocalRandom random = ThreadLocalRandom.current();
        return "" + LETTERS.charAt(random.nextInt(26)) + LETTERS.charAt(random.nextInt(26))
                + LETTERS.charAt(random.nextInt(26));
    }

    /** Saves a new active organization with its default settings row. */
    public static Organization create(
            OrganizationRepository organizations, OrganizationSettingRepository settings, String displayName) {
        Organization organization = organizations.save(Organization.create(
                displayName + " Private Limited",
                displayName,
                new Gstin(randomGstin()),
                ADDRESS,
                "+914400000002",
                "owner@" + displayName.toLowerCase().replaceAll("[^a-z]", "") + ".test"));
        settings.save(OrganizationSetting.defaultsFor(organization.getId()));
        return organization;
    }

    /** Saves a new active branch with the default schedule. */
    public static Branch createBranch(BranchRepository branches, long organizationId, String code, String name) {
        return branches.save(Branch.create(organizationId, code, name, ADDRESS, "+914400000003", true, false, null));
    }
}
