package com.bakeflow.organization.infrastructure.devdata;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.DevelopmentPasswords;
import com.bakeflow.organization.api.dto.AddressRequest;
import com.bakeflow.organization.api.dto.BranchCreateRequest;
import com.bakeflow.organization.api.dto.OrganizationRequest;
import com.bakeflow.organization.api.dto.StaffCreateRequest;
import com.bakeflow.organization.application.BranchService;
import com.bakeflow.organization.application.OrganizationService;
import com.bakeflow.organization.application.StaffManagementService;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * <b>{@code dev} profile only</b> (ADR-052): creates Chennai Delights Bakery with Anna Nagar (ANN), T. Nagar (TNG)
 * and Velachery (VEL) and one user per organization role, through the application services (domain rules, hashing
 * and audit apply; the audit actor is {@code SYSTEM}). Idempotent: does nothing when the organization exists. The
 * users' password is {@code bakeflow.dev-data.staff-password} with no forced change; usernames are listed in the
 * README.
 */
@Component
@Profile("dev")
@Order(DevDataSeeder.ORDER)
class DevDataSeeder implements ApplicationRunner {

    static final String ORGANIZATION = "Chennai Delights Bakery";

    /** Before module seeders that build on this data (catalog: {@code LOWEST_PRECEDENCE}). */
    static final int ORDER = Ordered.LOWEST_PRECEDENCE - 100;

    /** username → role and branch codes. */
    static final Map<String, List<String>> USERS = users();

    private static final Logger log = LoggerFactory.getLogger(DevDataSeeder.class);

    private final OrganizationRepository organizations;
    private final OrganizationService organizationService;
    private final BranchService branchService;
    private final StaffManagementService staffService;
    private final DevelopmentPasswords passwords;
    private final String staffPassword;

    DevDataSeeder(
            OrganizationRepository organizations,
            OrganizationService organizationService,
            BranchService branchService,
            StaffManagementService staffService,
            DevelopmentPasswords passwords,
            @Value("${bakeflow.dev-data.staff-password}") String staffPassword) {
        this.organizations = organizations;
        this.organizationService = organizationService;
        this.branchService = branchService;
        this.staffService = staffService;
        this.passwords = passwords;
        this.staffPassword = staffPassword;
    }

    private static Map<String, List<String>> users() {
        Map<String, List<String>> users = new LinkedHashMap<>();
        users.put("org.admin", List.of("ORG_ADMIN"));
        users.put("tng.manager", List.of("BRANCH_MANAGER", "TNG"));
        users.put("tng.staff", List.of("BRANCH_STAFF", "TNG"));
        users.put("ann.staff", List.of("BRANCH_STAFF", "ANN"));
        return users;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (organizations.existsByDisplayName(ORGANIZATION)) {
            log.info("Dev data already present ({}); nothing to do", ORGANIZATION);
            return;
        }
        long organizationId = organizationService
                .create(new OrganizationRequest(
                        "Chennai Delights Foods Private Limited",
                        ORGANIZATION,
                        "33AAACD5678E1ZS",
                        new AddressRequest("12, 2nd Avenue", "Anna Nagar", "Chennai", "600040"),
                        "+914423456789",
                        "accounts@chennaidelights.example"))
                .id();
        AuthenticatedStaff orgAdmin = new AuthenticatedStaff(0, organizationId, "ORG_ADMIN", 0, false);
        Map<String, Long> branchIds = new LinkedHashMap<>();
        branchIds.put("ANN", branch(orgAdmin, "ANN", "Anna Nagar", "600040", "+914426161234"));
        branchIds.put("TNG", branch(orgAdmin, "TNG", "T. Nagar", "600017", "+914424341234"));
        branchIds.put("VEL", branch(orgAdmin, "VEL", "Velachery", "600042", "+914422431234"));

        AuthenticatedStaff platform = new AuthenticatedStaff(0, null, "SUPER_ADMIN", 0, false);
        USERS.forEach((username, roleAndBranches) -> {
            List<Long> assigned = roleAndBranches.subList(1, roleAndBranches.size()).stream()
                    .map(branchIds::get)
                    .toList();
            long staffId = staffService
                    .create(
                            platform,
                            new StaffCreateRequest(
                                    username,
                                    fullName(username),
                                    null,
                                    roleAndBranches.getFirst(),
                                    assigned,
                                    organizationId))
                    .staff()
                    .id();
            passwords.setKnownPassword(staffId, staffPassword);
        });
        log.info("Dev data created: {} with ANN, TNG, VEL and users {}", ORGANIZATION, USERS.keySet());
    }

    private long branch(AuthenticatedStaff orgAdmin, String code, String name, String pincode, String phone) {
        return branchService
                .create(
                        orgAdmin,
                        new BranchCreateRequest(
                                code,
                                name,
                                new AddressRequest("1 Main Road", name, "Chennai", pincode),
                                phone,
                                true,
                                false,
                                null))
                .id();
    }

    private static String fullName(String username) {
        return switch (username) {
            case "org.admin" -> "Karthik Raman";
            case "tng.manager" -> "Lakshmi Narayanan";
            case "tng.staff" -> "Priya Kumar";
            default -> "Arun Selvam";
        };
    }
}
