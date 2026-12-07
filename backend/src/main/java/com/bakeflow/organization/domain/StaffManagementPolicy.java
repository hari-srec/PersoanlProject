package com.bakeflow.organization.domain;

import java.util.Collections;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Who may manage whom (ADR-047), as a pure function. Checks in this order and returns the first failure:
 * <ol>
 *   <li>{@link Decision#NOT_VISIBLE} – the actor may not even see the target (answered as 404);
 *   <li>{@link Decision#SELF} – no management action on yourself (422);
 *   <li>{@link Decision#RANK} – target's current and new role must rank strictly below the actor (SUPER_ADMIN may
 *       manage everyone, including other SUPER_ADMINs) (403);
 *   <li>{@link Decision#BRANCH} – a BRANCH_MANAGER acts only on staff whose branches are all their own and assigns only
 *       their own branches (403);
 *   <li>{@link Decision#INVALID_ASSIGNMENT} – role, organization and branches must fit: SUPER_ADMIN no organization,
 *       ORG_ADMIN no branches, branch roles at least one branch; platform and organization roles never swap (422).
 * </ol>
 * The last-active-ORG_ADMIN rule needs a database lock and lives in the service. Branch existence, organization and
 * activity are checked by the service as well (also {@code INVALID_ASSIGNMENT}).
 */
public class StaffManagementPolicy {

    public enum Action {
        CREATE,
        UPDATE_PROFILE,
        CHANGE_ROLE,
        CHANGE_BRANCHES,
        DEACTIVATE,
        REACTIVATE,
        UNLOCK,
        RESET_PASSWORD,
        MANAGE_SESSIONS
    }

    public enum Decision {
        ALLOWED,
        NOT_VISIBLE,
        SELF,
        RANK,
        BRANCH,
        INVALID_ASSIGNMENT
    }

    /** The signed-in manager: role from the token, branches from current data. */
    public record Actor(
            long staffId, StaffRole role, @Nullable Long organizationId, Set<Long> branchIds) {}

    /** The staff member acted on. */
    public record Target(
            long staffId, StaffRole role, @Nullable Long organizationId, Set<Long> branchIds) {}

    /**
     * The requested change: {@code newRole} / {@code newBranchIds} {@code null} = unchanged; {@code organizationId}
     * is the organization of a new account (CREATE only).
     */
    public record Change(
            Action action,
            @Nullable StaffRole newRole,
            @Nullable Set<Long> newBranchIds,
            @Nullable Long organizationId) {

        public static Change of(Action action) {
            return new Change(action, null, null, null);
        }
    }

    /** Whether the actor may see the target at all (lists and details). */
    public boolean canView(Actor actor, Target target) {
        if (actor.staffId() == target.staffId()) {
            return true;
        }
        return switch (actor.role()) {
            case SUPER_ADMIN -> true;
            case ORG_ADMIN ->
                actor.organizationId() != null && actor.organizationId().equals(target.organizationId());
            case BRANCH_MANAGER ->
                actor.organizationId() != null
                        && actor.organizationId().equals(target.organizationId())
                        && !Collections.disjoint(actor.branchIds(), target.branchIds());
            case BRANCH_STAFF -> false;
        };
    }

    public Decision decide(Actor actor, @Nullable Target target, Change change) {
        if (target != null && !canView(actor, target)) {
            return Decision.NOT_VISIBLE;
        }
        if (target != null && actor.staffId() == target.staffId()) {
            return Decision.SELF;
        }
        if (!rankAllows(actor, target, change.newRole())) {
            return Decision.RANK;
        }
        if (actor.role() == StaffRole.BRANCH_MANAGER && !branchesAllow(actor, target, change.newBranchIds())) {
            return Decision.BRANCH;
        }
        if (changesAssignment(change.action()) && !fits(target, change)) {
            return Decision.INVALID_ASSIGNMENT;
        }
        return Decision.ALLOWED;
    }

    private static boolean rankAllows(Actor actor, @Nullable Target target, @Nullable StaffRole newRole) {
        if (actor.role() == StaffRole.SUPER_ADMIN) {
            return true;
        }
        boolean currentBelow = target == null || target.role().ranksBelow(actor.role());
        boolean newBelow = newRole == null || newRole.ranksBelow(actor.role());
        boolean somethingToJudge = target != null || newRole != null;
        return somethingToJudge && currentBelow && newBelow;
    }

    private static boolean branchesAllow(Actor actor, @Nullable Target target, @Nullable Set<Long> newBranchIds) {
        boolean currentOwn = target == null || actor.branchIds().containsAll(target.branchIds());
        boolean newOwn = newBranchIds == null || actor.branchIds().containsAll(newBranchIds);
        return currentOwn && newOwn;
    }

    private static boolean changesAssignment(Action action) {
        return action == Action.CREATE || action == Action.CHANGE_ROLE || action == Action.CHANGE_BRANCHES;
    }

    private static boolean fits(@Nullable Target target, Change change) {
        StaffRole role = change.newRole() != null ? change.newRole() : target == null ? null : target.role();
        if (role == null) {
            return false;
        }
        Set<Long> branches =
                change.newBranchIds() != null ? change.newBranchIds() : target == null ? Set.of() : target.branchIds();
        Long organizationId = target == null ? change.organizationId() : target.organizationId();
        if (target != null && (target.role() == StaffRole.SUPER_ADMIN) != (role == StaffRole.SUPER_ADMIN)) {
            return false; // platform and organization accounts never swap
        }
        return switch (role) {
            case SUPER_ADMIN -> organizationId == null && branches.isEmpty();
            case ORG_ADMIN -> organizationId != null && branches.isEmpty();
            case BRANCH_MANAGER, BRANCH_STAFF -> organizationId != null && !branches.isEmpty();
        };
    }
}
