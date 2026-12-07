package com.bakeflow.organization.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.organization.domain.StaffManagementPolicy.Actor;
import com.bakeflow.organization.domain.StaffManagementPolicy.Change;
import com.bakeflow.organization.domain.StaffManagementPolicy.Target;
import java.util.Arrays;
import java.util.Set;
import java.util.stream.Collectors;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * ADR-047 as a table. Columns: actor role, actor organization, actor branches; target role, target organization,
 * target branches (ids separated by space, "-" for none; target role "-" = no target (create), "self" = the actor
 * itself); action; new role ("-" = unchanged); new branches ("-" = unchanged, "none" = explicitly empty); expected
 * decision.
 */
class StaffManagementPolicyTest {

    private final StaffManagementPolicy policy = new StaffManagementPolicy();

    @ParameterizedTest(name = "{0}@{1}[{2}] {6} {3}@{4}[{5}] → role {7}, branches {8} = {9}")
    @CsvSource({
        // ---- self, for every action ----
        "ORG_ADMIN,1,-,self,1,-,UPDATE_PROFILE,-,-,SELF",
        "ORG_ADMIN,1,-,self,1,-,CHANGE_ROLE,BRANCH_MANAGER,10,SELF",
        "ORG_ADMIN,1,-,self,1,-,DEACTIVATE,-,-,SELF",
        "ORG_ADMIN,1,-,self,1,-,REACTIVATE,-,-,SELF",
        "ORG_ADMIN,1,-,self,1,-,UNLOCK,-,-,SELF",
        "ORG_ADMIN,1,-,self,1,-,RESET_PASSWORD,-,-,SELF",
        "ORG_ADMIN,1,-,self,1,-,MANAGE_SESSIONS,-,-,SELF",
        "BRANCH_MANAGER,1,10,self,1,10,CHANGE_BRANCHES,-,10 11,SELF",
        "BRANCH_STAFF,1,10,self,1,10,UNLOCK,-,-,SELF",
        "SUPER_ADMIN,-,-,self,-,-,DEACTIVATE,-,-,SELF",
        // ---- SUPER_ADMIN ----
        "SUPER_ADMIN,-,-,SUPER_ADMIN,-,-,DEACTIVATE,-,-,ALLOWED",
        "SUPER_ADMIN,-,-,ORG_ADMIN,1,-,DEACTIVATE,-,-,ALLOWED",
        "SUPER_ADMIN,-,-,ORG_ADMIN,2,-,RESET_PASSWORD,-,-,ALLOWED",
        "SUPER_ADMIN,-,-,BRANCH_STAFF,1,10,CHANGE_ROLE,ORG_ADMIN,none,ALLOWED",
        "SUPER_ADMIN,-,-,BRANCH_STAFF,1,10,CHANGE_ROLE,ORG_ADMIN,-,INVALID_ASSIGNMENT",
        "SUPER_ADMIN,-,-,-,1,-,CREATE,ORG_ADMIN,-,ALLOWED",
        "SUPER_ADMIN,-,-,-,-,-,CREATE,SUPER_ADMIN,-,ALLOWED",
        "SUPER_ADMIN,-,-,BRANCH_STAFF,1,10,CHANGE_ROLE,SUPER_ADMIN,-,INVALID_ASSIGNMENT",
        "SUPER_ADMIN,-,-,SUPER_ADMIN,-,-,CHANGE_ROLE,ORG_ADMIN,-,INVALID_ASSIGNMENT",
        // ---- ORG_ADMIN ----
        "ORG_ADMIN,1,-,BRANCH_MANAGER,1,10,DEACTIVATE,-,-,ALLOWED",
        "ORG_ADMIN,1,-,BRANCH_STAFF,1,10,UNLOCK,-,-,ALLOWED",
        "ORG_ADMIN,1,-,BRANCH_STAFF,1,10,CHANGE_ROLE,BRANCH_MANAGER,-,ALLOWED",
        "ORG_ADMIN,1,-,BRANCH_MANAGER,1,10,CHANGE_ROLE,BRANCH_STAFF,-,ALLOWED",
        "ORG_ADMIN,1,-,BRANCH_STAFF,1,10,CHANGE_BRANCHES,-,11 12,ALLOWED",
        "ORG_ADMIN,1,-,-,1,-,CREATE,BRANCH_MANAGER,10,ALLOWED",
        "ORG_ADMIN,1,-,ORG_ADMIN,1,-,DEACTIVATE,-,-,RANK",
        "ORG_ADMIN,1,-,ORG_ADMIN,1,-,RESET_PASSWORD,-,-,RANK",
        "ORG_ADMIN,1,-,BRANCH_STAFF,1,10,CHANGE_ROLE,ORG_ADMIN,-,RANK",
        "ORG_ADMIN,1,-,-,1,-,CREATE,ORG_ADMIN,-,RANK",
        "ORG_ADMIN,1,-,-,1,-,CREATE,SUPER_ADMIN,-,RANK",
        "ORG_ADMIN,1,-,BRANCH_STAFF,2,20,DEACTIVATE,-,-,NOT_VISIBLE",
        "ORG_ADMIN,1,-,SUPER_ADMIN,-,-,DEACTIVATE,-,-,NOT_VISIBLE",
        // ---- BRANCH_MANAGER ----
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,10,DEACTIVATE,-,-,ALLOWED",
        "BRANCH_MANAGER,1,10 11,BRANCH_STAFF,1,10 11,RESET_PASSWORD,-,-,ALLOWED",
        "BRANCH_MANAGER,1,10 11,BRANCH_STAFF,1,10,CHANGE_BRANCHES,-,10 11,ALLOWED",
        "BRANCH_MANAGER,1,10,-,1,-,CREATE,BRANCH_STAFF,10,ALLOWED",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,10,CHANGE_ROLE,BRANCH_STAFF,-,ALLOWED",
        "BRANCH_MANAGER,1,10,-,1,-,CREATE,ORG_ADMIN,-,RANK",
        "BRANCH_MANAGER,1,10,-,1,-,CREATE,BRANCH_MANAGER,10,RANK",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,10,CHANGE_ROLE,BRANCH_MANAGER,-,RANK",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,10,CHANGE_ROLE,ORG_ADMIN,-,RANK",
        "BRANCH_MANAGER,1,10,BRANCH_MANAGER,1,10,DEACTIVATE,-,-,RANK",
        "BRANCH_MANAGER,1,10,ORG_ADMIN,1,-,DEACTIVATE,-,-,NOT_VISIBLE",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,10 11,DEACTIVATE,-,-,BRANCH",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,10,CHANGE_BRANCHES,-,10 11,BRANCH",
        "BRANCH_MANAGER,1,10 11,BRANCH_STAFF,1,10 11,CHANGE_BRANCHES,-,none,INVALID_ASSIGNMENT",
        "BRANCH_MANAGER,1,10,-,1,-,CREATE,BRANCH_STAFF,11,BRANCH",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,1,11,DEACTIVATE,-,-,NOT_VISIBLE",
        "BRANCH_MANAGER,1,10,BRANCH_STAFF,2,10,DEACTIVATE,-,-,NOT_VISIBLE",
        // ---- BRANCH_STAFF ----
        "BRANCH_STAFF,1,10,BRANCH_STAFF,1,10,DEACTIVATE,-,-,NOT_VISIBLE",
        "BRANCH_STAFF,1,10,-,1,-,CREATE,BRANCH_STAFF,10,RANK",
        // ---- role and branches must fit ----
        "ORG_ADMIN,1,-,-,1,-,CREATE,BRANCH_STAFF,-,INVALID_ASSIGNMENT",
        "SUPER_ADMIN,-,-,-,1,-,CREATE,ORG_ADMIN,10,INVALID_ASSIGNMENT",
        "SUPER_ADMIN,-,-,-,1,-,CREATE,SUPER_ADMIN,-,INVALID_ASSIGNMENT",
        "SUPER_ADMIN,-,-,-,-,-,CREATE,ORG_ADMIN,-,INVALID_ASSIGNMENT",
        "ORG_ADMIN,1,-,BRANCH_STAFF,1,10,CHANGE_ROLE,BRANCH_MANAGER,-,ALLOWED",
        "SUPER_ADMIN,-,-,BRANCH_STAFF,1,10,CHANGE_ROLE,ORG_ADMIN,10,INVALID_ASSIGNMENT",
        "ORG_ADMIN,1,-,BRANCH_STAFF,1,10,CHANGE_BRANCHES,-,none,INVALID_ASSIGNMENT",
        "ORG_ADMIN,1,-,BRANCH_MANAGER,1,10,CHANGE_ROLE,ORG_ADMIN,none,RANK",
        "SUPER_ADMIN,-,-,ORG_ADMIN,1,-,CHANGE_ROLE,BRANCH_MANAGER,10 11,ALLOWED"
    })
    void decides(
            String actorRole,
            String actorOrg,
            String actorBranches,
            String targetRole,
            String targetOrg,
            String targetBranches,
            StaffManagementPolicy.Action action,
            String newRole,
            String newBranches,
            StaffManagementPolicy.Decision expected) {
        Actor actor = new Actor(1L, StaffRole.of(actorRole), id(actorOrg), ids(actorBranches));
        Target target = "-".equals(targetRole)
                ? null
                : "self".equals(targetRole)
                        ? new Target(1L, actor.role(), actor.organizationId(), actor.branchIds())
                        : new Target(2L, StaffRole.of(targetRole), id(targetOrg), ids(targetBranches));
        Change change = new Change(
                action,
                "-".equals(newRole) ? null : StaffRole.of(newRole),
                "-".equals(newBranches) ? null : "none".equals(newBranches) ? Set.of() : ids(newBranches),
                id(targetOrg));

        assertThat(policy.decide(actor, target, change)).isEqualTo(expected);
    }

    private static Long id(String value) {
        return "-".equals(value) ? null : Long.valueOf(value);
    }

    private static Set<Long> ids(String value) {
        return "-".equals(value)
                ? Set.of()
                : Arrays.stream(value.split(" ")).map(Long::valueOf).collect(Collectors.toSet());
    }
}
