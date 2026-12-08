package com.bakeflow.organization.application;

import com.bakeflow.audit.AuditChange;
import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.IssuedTemporaryPassword;
import com.bakeflow.auth.NewStaffAccount;
import com.bakeflow.auth.StaffAccountApi;
import com.bakeflow.auth.StaffAccountChange;
import com.bakeflow.auth.StaffAccountView;
import com.bakeflow.organization.api.dto.SessionResponse;
import com.bakeflow.organization.api.dto.StaffBranchResponse;
import com.bakeflow.organization.api.dto.StaffBranchesRequest;
import com.bakeflow.organization.api.dto.StaffCreateRequest;
import com.bakeflow.organization.api.dto.StaffResponse;
import com.bakeflow.organization.api.dto.StaffRoleChangeRequest;
import com.bakeflow.organization.api.dto.StaffRoleResponse;
import com.bakeflow.organization.api.dto.StaffStatusRequest;
import com.bakeflow.organization.api.dto.StaffSummaryResponse;
import com.bakeflow.organization.api.dto.StaffUpdateRequest;
import com.bakeflow.organization.api.dto.TemporaryPasswordResponse;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.organization.domain.StaffBranchAssignment;
import com.bakeflow.organization.domain.StaffManagementPolicy;
import com.bakeflow.organization.domain.StaffManagementPolicy.Action;
import com.bakeflow.organization.domain.StaffManagementPolicy.Actor;
import com.bakeflow.organization.domain.StaffManagementPolicy.Change;
import com.bakeflow.organization.domain.StaffManagementPolicy.Decision;
import com.bakeflow.organization.domain.StaffManagementPolicy.Target;
import com.bakeflow.organization.domain.StaffRole;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ForbiddenException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.SharedErrorCode;
import com.bakeflow.shared.error.ValidationException;
import com.bakeflow.shared.web.PageResponse;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Staff management (staff-api.md, ADR-047, ADR-050): visibility and authority come from {@link StaffManagementPolicy},
 * account changes from auth's {@link StaffAccountApi}, branch assignments from this module. Every action is audited
 * without passwords, hashes or tokens. Operations that can reduce the number of active ORG_ADMINs lock the
 * organization row first (race-safe last-ORG_ADMIN rule).
 */
@Service
public class StaffManagementService {

    static final Set<String> SORTABLE = Set.of("fullName", "username", "createdAt", "lastLoginAt");
    private static final String STAFF_USER = "STAFF_USER";

    private final StaffAccountApi accounts;
    private final StaffBranchAssignmentRepository assignments;
    private final BranchRepository branches;
    private final OrganizationRepository organizations;
    private final OwnOrganization ownOrganization;
    private final StaffManagementPolicy policy = new StaffManagementPolicy();
    private final AuditRecorder audit;

    public StaffManagementService(
            StaffAccountApi accounts,
            StaffBranchAssignmentRepository assignments,
            BranchRepository branches,
            OrganizationRepository organizations,
            OwnOrganization ownOrganization,
            AuditRecorder audit) {
        this.accounts = accounts;
        this.assignments = assignments;
        this.branches = branches;
        this.organizations = organizations;
        this.ownOrganization = ownOrganization;
        this.audit = audit;
    }

    // ---------- reads ----------

    @Transactional(readOnly = true)
    public PageResponse<StaffSummaryResponse> list(
            AuthenticatedStaff caller,
            @Nullable Long organizationId,
            @Nullable String role,
            @Nullable Long branchId,
            @Nullable Boolean active,
            @Nullable String query,
            Pageable pageable) {
        Actor actor = actor(caller);
        long scope = listScope(caller, organizationId);
        Map<Long, Branch> branchById = branchesOf(scope);
        Map<Long, Set<Long>> branchIdsByStaff = assignmentsOf(scope);
        String q = query == null ? null : query.trim().toLowerCase(Locale.ROOT);
        Comparator<StaffAccountView> order = comparator(pageable.getSort());
        List<StaffSummaryResponse> visible = accounts.findByOrganization(scope).stream()
                .filter(a -> policy.canView(actor, target(a, branchIdsByStaff)))
                .filter(a -> role == null || a.role().code().equals(role))
                .filter(a -> branchId == null
                        || branchIdsByStaff.getOrDefault(a.id(), Set.of()).contains(branchId))
                .filter(a -> active == null || a.active() == active)
                .filter(a -> q == null
                        || q.isEmpty()
                        || a.username().contains(q)
                        || a.fullName().toLowerCase(Locale.ROOT).contains(q))
                .sorted(order)
                .map(a -> summary(actor, a, branchIdsByStaff, branchById))
                .toList();
        int from = (int) Math.min(pageable.getOffset(), visible.size());
        int to = Math.min(from + pageable.getPageSize(), visible.size());
        return PageResponse.of(
                new PageImpl<>(visible.subList(from, to), pageable, visible.size()), Function.identity());
    }

    @Transactional(readOnly = true)
    public StaffResponse get(AuthenticatedStaff caller, long staffId) {
        Actor actor = actor(caller);
        StaffAccountView account = visibleAccount(actor, staffId);
        return response(actor, account);
    }

    /** {@code GET /branches/{branchId}/staff}: branch scope is already checked; still filtered by visibility. */
    @Transactional(readOnly = true)
    public List<StaffSummaryResponse> listOfBranch(AuthenticatedStaff caller, long branchId) {
        Actor actor = actor(caller);
        long organizationId = Objects.requireNonNull(caller.organizationId());
        Set<Long> staffIds = assignments.findAllByOrganizationIdAndBranchId(organizationId, branchId).stream()
                .map(StaffBranchAssignment::getStaffUserId)
                .collect(Collectors.toSet());
        Map<Long, Branch> branchById = branchesOf(organizationId);
        Map<Long, Set<Long>> branchIdsByStaff = assignmentsOf(organizationId);
        return accounts.findByOrganization(organizationId).stream()
                .filter(a -> staffIds.contains(a.id()))
                .filter(a -> policy.canView(actor, target(a, branchIdsByStaff)))
                .sorted(Comparator.comparing(StaffAccountView::fullName, String.CASE_INSENSITIVE_ORDER))
                .map(a -> summary(actor, a, branchIdsByStaff, branchById))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SessionResponse> sessions(AuthenticatedStaff caller, long staffId) {
        Actor actor = actor(caller);
        authorize(actor, visibleAccount(actor, staffId), Change.of(Action.MANAGE_SESSIONS));
        return accounts.activeSessions(staffId).stream()
                .map(s -> new SessionResponse(
                        s.id(),
                        s.createdAt(),
                        s.lastRefreshedAt(),
                        s.expiresAt(),
                        s.userAgent(),
                        IpMasking.mask(s.clientIp())))
                .toList();
    }

    // ---------- create ----------

    @Transactional
    public TemporaryPasswordResponse create(AuthenticatedStaff caller, StaffCreateRequest request) {
        Actor actor = actor(caller);
        StaffRole role = StaffRole.of(request.roleCode());
        Long organizationId = createScope(caller, role, request.organizationId());
        Set<Long> branchIds = request.branchIds() == null ? Set.of() : Set.copyOf(request.branchIds());
        enforce(policy.decide(actor, null, new Change(Action.CREATE, role, branchIds, organizationId)));
        if (organizationId != null) {
            requireAssignableBranches(organizationId, branchIds);
        }
        if (accounts.usernameExists(request.username())) {
            throw new BusinessRuleException(
                    OrganizationErrorCode.STAFF_USERNAME_TAKEN, "This username is already taken.");
        }
        requireEmailFree(request.email(), null);

        IssuedTemporaryPassword issued = accounts.create(new NewStaffAccount(
                organizationId, role.name(), request.username(), request.fullName(), request.email()));
        long staffId = issued.account().id();
        if (organizationId != null) {
            for (Long branchId : branchIds) {
                assignments.save(StaffBranchAssignment.of(organizationId, staffId, branch(organizationId, branchId)));
            }
        }
        Map<String, @Nullable Object> after = new LinkedHashMap<>();
        after.put("username", issued.account().username());
        after.put("fullName", issued.account().fullName());
        after.put("role", role.name());
        after.put("branchIds", new TreeSet<>(branchIds));
        audit.record(AuditEntryRequest.of("STAFF_CREATED", STAFF_USER, staffId)
                .withScope(organizationId, null)
                .withChange(null, after)
                .withSummary("Staff member " + issued.account().username() + " created as " + role.name()));
        return new TemporaryPasswordResponse(
                response(actor, reload(staffId)), issued.temporaryPassword(), issued.expiresAt());
    }

    // ---------- changes ----------

    @Transactional
    public StaffResponse updateProfile(AuthenticatedStaff caller, long staffId, StaffUpdateRequest request) {
        Actor actor = actor(caller);
        StaffAccountView before = visibleAccount(actor, staffId);
        authorize(actor, before, Change.of(Action.UPDATE_PROFILE));
        requireEmailFree(request.email(), staffId);
        StaffAccountView after =
                accounts.updateProfile(staffId, request.fullName(), request.email(), request.version());
        AuditChange change = AuditChange.between(profile(before), profile(after));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("STAFF_UPDATED", STAFF_USER, staffId)
                    .withScope(after.organizationId(), null)
                    .withChange(change.before(), change.after())
                    .withSummary("Staff profile updated: "
                            + String.join(", ", change.after().keySet())));
        }
        return response(actor, after);
    }

    @Transactional
    public StaffResponse changeRole(AuthenticatedStaff caller, long staffId, StaffRoleChangeRequest request) {
        lockCallerOrganization(caller);
        Actor actor = actor(caller);
        StaffAccountView before = visibleAccount(actor, staffId);
        StaffRole newRole = StaffRole.of(request.roleCode());
        if (newRole.name().equals(before.role().code())) {
            throw ValidationException.of("roleCode", "is already the staff member's role");
        }
        Set<Long> newBranchIds = request.branchIds() == null ? null : Set.copyOf(request.branchIds());
        Set<Long> beforeBranches = branchIdsOf(before);
        authorize(actor, before, new Change(Action.CHANGE_ROLE, newRole, newBranchIds, null));
        Long organizationId = before.organizationId();
        if (organizationId != null && newBranchIds != null) {
            requireAssignableBranches(organizationId, newBranchIds);
        }
        if (StaffRole.ORG_ADMIN.name().equals(before.role().code())) {
            requireAnotherActiveOrgAdmin(before);
        }

        StaffAccountChange changed = accounts.changeRole(staffId, newRole.name(), request.version());
        if (organizationId != null && newBranchIds != null) {
            replaceAssignments(organizationId, staffId, newBranchIds);
        }
        Map<String, @Nullable Object> beforeState = new LinkedHashMap<>();
        Map<String, @Nullable Object> afterState = new LinkedHashMap<>();
        beforeState.put("role", before.role().code());
        afterState.put("role", newRole.name());
        if (newBranchIds != null && !newBranchIds.equals(beforeBranches)) {
            beforeState.put("branchIds", new TreeSet<>(beforeBranches));
            afterState.put("branchIds", new TreeSet<>(newBranchIds));
        }
        afterState.put("sessionsRevoked", changed.sessionsRevoked());
        audit.record(AuditEntryRequest.of("STAFF_ROLE_CHANGED", STAFF_USER, staffId)
                .withScope(organizationId, null)
                .withChange(beforeState, afterState)
                .withSummary("Role changed from " + before.role().code() + " to " + newRole.name() + "; "
                        + changed.sessionsRevoked() + " sessions revoked"));
        return response(actor, reload(staffId));
    }

    /** Replaces the branch set; takes effect on the next request without revoking sessions (ADR-048). */
    @Transactional
    public StaffResponse changeBranches(AuthenticatedStaff caller, long staffId, StaffBranchesRequest request) {
        Actor actor = actor(caller);
        StaffAccountView account = visibleAccount(actor, staffId);
        Set<Long> newBranchIds = Set.copyOf(request.branchIds());
        authorize(actor, account, new Change(Action.CHANGE_BRANCHES, null, newBranchIds, null));
        long organizationId = Objects.requireNonNull(account.organizationId());
        requireAssignableBranches(organizationId, newBranchIds);
        Set<Long> before = branchIdsOf(account);
        accounts.bumpVersion(staffId, request.version());
        if (!before.equals(newBranchIds)) {
            replaceAssignments(organizationId, staffId, newBranchIds);
            audit.record(AuditEntryRequest.of("STAFF_BRANCHES_CHANGED", STAFF_USER, staffId)
                    .withScope(organizationId, null)
                    .withChange(
                            Map.of("branchIds", new TreeSet<>(before)),
                            Map.of("branchIds", new TreeSet<>(newBranchIds)))
                    .withSummary("Branch assignments changed"));
        }
        return response(actor, reload(staffId));
    }

    @Transactional
    public StaffResponse deactivate(AuthenticatedStaff caller, long staffId, StaffStatusRequest request) {
        lockCallerOrganization(caller);
        Actor actor = actor(caller);
        StaffAccountView before = visibleAccount(actor, staffId);
        authorize(actor, before, Change.of(Action.DEACTIVATE));
        if (!before.active()) {
            throw new BusinessRuleException(SharedErrorCode.CONFLICT, "The staff member is already inactive.");
        }
        if (StaffRole.ORG_ADMIN.name().equals(before.role().code())) {
            requireAnotherActiveOrgAdmin(before);
        }
        StaffAccountChange changed = accounts.deactivate(staffId, request.version());
        audit.record(AuditEntryRequest.of("STAFF_DEACTIVATED", STAFF_USER, staffId)
                .withScope(before.organizationId(), null)
                .withChange(
                        Map.of("active", true), Map.of("active", false, "sessionsRevoked", changed.sessionsRevoked()))
                .withSummary(withReason("Staff member deactivated", request.reason())));
        return response(actor, changed.account());
    }

    @Transactional
    public StaffResponse reactivate(AuthenticatedStaff caller, long staffId, StaffStatusRequest request) {
        Actor actor = actor(caller);
        StaffAccountView before = visibleAccount(actor, staffId);
        authorize(actor, before, Change.of(Action.REACTIVATE));
        if (before.active()) {
            throw new BusinessRuleException(SharedErrorCode.CONFLICT, "The staff member is already active.");
        }
        StaffAccountView after = accounts.reactivate(staffId, request.version());
        audit.record(AuditEntryRequest.of("STAFF_REACTIVATED", STAFF_USER, staffId)
                .withScope(before.organizationId(), null)
                .withChange(Map.of("active", false), Map.of("active", true))
                .withSummary(withReason("Staff member reactivated", request.reason())));
        return response(actor, after);
    }

    @Transactional
    public StaffResponse unlock(AuthenticatedStaff caller, long staffId) {
        Actor actor = actor(caller);
        authorize(actor, visibleAccount(actor, staffId), Change.of(Action.UNLOCK));
        StaffAccountView before = accounts.unlock(staffId);
        Map<String, @Nullable Object> beforeState = new LinkedHashMap<>();
        beforeState.put("failedLoginCount", before.failedLoginCount());
        beforeState.put(
                "lockedUntil",
                before.lockedUntil() == null ? null : before.lockedUntil().toString());
        audit.record(AuditEntryRequest.of("STAFF_UNLOCKED", STAFF_USER, staffId)
                .withScope(before.organizationId(), null)
                .withChange(beforeState, Map.of("failedLoginCount", 0))
                .withSummary("Staff account unlocked"));
        return response(actor, reload(staffId));
    }

    /** New temporary password (shown once), unlock, all sessions revoked (ADR-051). Never audited or logged. */
    @Transactional
    public TemporaryPasswordResponse resetPassword(AuthenticatedStaff caller, long staffId) {
        Actor actor = actor(caller);
        authorize(actor, visibleAccount(actor, staffId), Change.of(Action.RESET_PASSWORD));
        IssuedTemporaryPassword issued = accounts.resetPassword(staffId);
        audit.record(AuditEntryRequest.of("STAFF_PASSWORD_RESET", STAFF_USER, staffId)
                .withScope(issued.account().organizationId(), null)
                .withChange(
                        null,
                        Map.of(
                                "passwordChangeRequired", true,
                                "temporaryPasswordExpiresAt", issued.expiresAt().toString(),
                                "sessionsRevoked", issued.sessionsRevoked()))
                .withSummary("Temporary password issued; " + issued.sessionsRevoked() + " sessions revoked"));
        return new TemporaryPasswordResponse(
                response(actor, issued.account()), issued.temporaryPassword(), issued.expiresAt());
    }

    @Transactional
    public void revokeSession(AuthenticatedStaff caller, long staffId, long sessionId) {
        Actor actor = actor(caller);
        StaffAccountView account = visibleAccount(actor, staffId);
        authorize(actor, account, Change.of(Action.MANAGE_SESSIONS));
        if (!accounts.revokeSession(staffId, sessionId)) {
            throw new ResourceNotFoundException("Session", sessionId);
        }
        audit.record(AuditEntryRequest.of("STAFF_SESSION_REVOKED", "STAFF_SESSION", sessionId)
                .withScope(account.organizationId(), null)
                .withChange(null, Map.of("staffUserId", staffId))
                .withSummary("Session signed out by an administrator"));
    }

    @Transactional
    public int revokeAllSessions(AuthenticatedStaff caller, long staffId) {
        Actor actor = actor(caller);
        StaffAccountView account = visibleAccount(actor, staffId);
        authorize(actor, account, Change.of(Action.MANAGE_SESSIONS));
        int revoked = accounts.revokeAllSessions(staffId);
        audit.record(AuditEntryRequest.of("STAFF_SESSIONS_REVOKED", STAFF_USER, staffId)
                .withScope(account.organizationId(), null)
                .withChange(null, Map.of("sessionsRevoked", revoked))
                .withSummary(revoked + " sessions signed out by an administrator"));
        return revoked;
    }

    // ---------- rules ----------

    /** The caller as policy actor; branch roles' branches from current data; inactive organization → 403. */
    private Actor actor(AuthenticatedStaff caller) {
        StaffRole role = StaffRole.of(caller.roleCode());
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            return new Actor(caller.staffUserId(), role, null, Set.of());
        }
        ownOrganization.requireActive(caller);
        Set<Long> branchIds =
                assignments.findAllByOrganizationIdAndStaffUserId(organizationId, caller.staffUserId()).stream()
                        .map(StaffBranchAssignment::getBranchId)
                        .collect(Collectors.toSet());
        return new Actor(caller.staffUserId(), role, organizationId, branchIds);
    }

    /** The target if it exists and the actor may see it; otherwise 404 (other organizations included). */
    private StaffAccountView visibleAccount(Actor actor, long staffId) {
        StaffAccountView account = accounts.find(staffId).orElseThrow(() -> notFound(staffId));
        boolean otherOrganization = actor.role() != StaffRole.SUPER_ADMIN
                && !Objects.equals(actor.organizationId(), account.organizationId());
        if (otherOrganization || !policy.canView(actor, target(account, null))) {
            throw notFound(staffId);
        }
        return account;
    }

    private void authorize(Actor actor, StaffAccountView account, Change change) {
        enforce(policy.decide(actor, target(account, null), change));
    }

    private static void enforce(Decision decision) {
        switch (decision) {
            case ALLOWED -> {
                // nothing to do
            }
            case NOT_VISIBLE -> throw new ResourceNotFoundException("Staff member", "requested");
            case SELF ->
                throw new BusinessRuleException(
                        OrganizationErrorCode.SELF_MANAGEMENT_DENIED,
                        "You cannot change your own role, branches, status, lock or password here.");
            case RANK, BRANCH ->
                throw new ForbiddenException(
                        OrganizationErrorCode.STAFF_MANAGEMENT_DENIED,
                        "You are not allowed to manage this staff member or assign this role or branch.");
            case INVALID_ASSIGNMENT -> throw invalidAssignment();
        }
    }

    /**
     * ADR-047 rule 6: the organization row is locked (by {@link #lockCallerOrganization} or here) before the active
     * ORG_ADMINs are counted with a locking read, so two concurrent removals are serialised and one fails.
     */
    private void requireAnotherActiveOrgAdmin(StaffAccountView target) {
        Long organizationId = target.organizationId();
        if (organizationId == null || !target.active()) {
            return;
        }
        Organization organization =
                organizations.findByIdForUpdate(organizationId).orElseThrow();
        if (organization.isActive() && accounts.countActiveOrgAdmins(organizationId) <= 1) {
            throw new BusinessRuleException(
                    OrganizationErrorCode.LAST_ORG_ADMIN,
                    "An organization must keep at least one active organization administrator.");
        }
    }

    /** Takes the organization lock as the first statement, for callers that belong to an organization. */
    private void lockCallerOrganization(AuthenticatedStaff caller) {
        Long organizationId = caller.organizationId();
        if (organizationId != null) {
            organizations.findByIdForUpdate(organizationId);
        }
    }

    private void requireAssignableBranches(long organizationId, Set<Long> branchIds) {
        if (branchIds.isEmpty()) {
            return;
        }
        List<Branch> found = branches.findAllByOrganizationIdAndIdIn(organizationId, branchIds);
        if (found.size() != branchIds.size() || found.stream().anyMatch(b -> !b.isActive())) {
            throw invalidAssignment();
        }
    }

    private void requireEmailFree(@Nullable String email, @Nullable Long exceptStaffId) {
        if (email != null && !email.isBlank() && accounts.emailInUse(email, exceptStaffId)) {
            throw ValidationException.of("email", "is already used by another account");
        }
    }

    /** SUPER_ADMIN must name an organization for organization roles and none for SUPER_ADMIN; others never. */
    private @Nullable Long createScope(AuthenticatedStaff caller, StaffRole role, @Nullable Long requested) {
        if (caller.organizationId() != null) {
            if (requested != null) {
                throw ValidationException.of("organizationId", "must not be set");
            }
            return caller.organizationId();
        }
        if (role == StaffRole.SUPER_ADMIN) {
            if (requested != null) {
                throw ValidationException.of("organizationId", "must be empty for SUPER_ADMIN");
            }
            return null;
        }
        if (requested == null) {
            throw ValidationException.of("organizationId", "is required");
        }
        Organization organization = organizations
                .findById(requested)
                .orElseThrow(() -> ValidationException.of("organizationId", "does not exist"));
        if (!organization.isActive()) {
            throw new ForbiddenException(OrganizationErrorCode.INACTIVE, "The organization is inactive.");
        }
        return requested;
    }

    private long listScope(AuthenticatedStaff caller, @Nullable Long requested) {
        if (caller.organizationId() != null) {
            if (requested != null) {
                throw ValidationException.of("organizationId", "must not be set");
            }
            return caller.organizationId();
        }
        if (requested == null) {
            throw ValidationException.of("organizationId", "is required");
        }
        if (organizations.findById(requested).isEmpty()) {
            throw new ResourceNotFoundException("Organization", requested);
        }
        return requested;
    }

    private void replaceAssignments(long organizationId, long staffId, Set<Long> newBranchIds) {
        Set<Long> kept = new HashSet<>();
        for (StaffBranchAssignment existing :
                assignments.findAllByOrganizationIdAndStaffUserId(organizationId, staffId)) {
            if (newBranchIds.contains(existing.getBranchId())) {
                kept.add(existing.getBranchId());
            } else {
                assignments.delete(existing);
            }
        }
        for (Long branchId : newBranchIds) {
            if (!kept.contains(branchId)) {
                assignments.save(StaffBranchAssignment.of(organizationId, staffId, branch(organizationId, branchId)));
            }
        }
    }

    // ---------- mapping ----------

    private Target target(StaffAccountView account, @Nullable Map<Long, Set<Long>> branchIdsByStaff) {
        Set<Long> branchIds =
                branchIdsByStaff != null ? branchIdsByStaff.getOrDefault(account.id(), Set.of()) : branchIdsOf(account);
        return new Target(account.id(), StaffRole.of(account.role().code()), account.organizationId(), branchIds);
    }

    private Set<Long> branchIdsOf(StaffAccountView account) {
        Long organizationId = account.organizationId();
        if (organizationId == null) {
            return Set.of();
        }
        return assignments.findAllByOrganizationIdAndStaffUserId(organizationId, account.id()).stream()
                .map(StaffBranchAssignment::getBranchId)
                .collect(Collectors.toSet());
    }

    private StaffResponse response(Actor actor, StaffAccountView account) {
        Long organizationId = account.organizationId();
        Map<Long, Branch> branchById = organizationId == null ? Map.of() : branchesOf(organizationId);
        Set<Long> branchIds = branchIdsOf(account);
        List<StaffBranchResponse> branchResponses = branchResponses(branchIds, branchById);
        Target target = new Target(account.id(), StaffRole.of(account.role().code()), organizationId, branchIds);
        return new StaffResponse(
                account.id(),
                organizationId,
                account.username(),
                account.fullName(),
                account.email(),
                role(account),
                branchResponses,
                hasActiveBranch(account, branchResponses),
                account.active(),
                account.locked(),
                account.lockedUntil(),
                account.passwordChangeRequired(),
                account.temporaryPasswordExpiresAt(),
                account.lastLoginAt(),
                account.activeSessionCount(),
                policy.decide(actor, target, Change.of(Action.UPDATE_PROFILE)) == Decision.ALLOWED,
                account.version(),
                account.createdAt(),
                account.updatedAt());
    }

    private StaffSummaryResponse summary(
            Actor actor,
            StaffAccountView account,
            Map<Long, Set<Long>> branchIdsByStaff,
            Map<Long, Branch> branchById) {
        Set<Long> branchIds = branchIdsByStaff.getOrDefault(account.id(), Set.of());
        List<StaffBranchResponse> branchResponses = branchResponses(branchIds, branchById);
        Target target =
                new Target(account.id(), StaffRole.of(account.role().code()), account.organizationId(), branchIds);
        return new StaffSummaryResponse(
                account.id(),
                account.username(),
                account.fullName(),
                role(account),
                branchResponses,
                hasActiveBranch(account, branchResponses),
                account.active(),
                account.locked(),
                account.lastLoginAt(),
                policy.decide(actor, target, Change.of(Action.UPDATE_PROFILE)) == Decision.ALLOWED);
    }

    private static List<StaffBranchResponse> branchResponses(Set<Long> branchIds, Map<Long, Branch> branchById) {
        return branchIds.stream()
                .map(branchById::get)
                .filter(Objects::nonNull)
                .sorted(Comparator.comparing(Branch::getCode))
                .map(b -> new StaffBranchResponse(
                        Objects.requireNonNull(b.getId()), b.getCode(), b.getName(), b.isActive()))
                .toList();
    }

    /** False only for branch roles whose branches are all inactive (or who have none). */
    private static boolean hasActiveBranch(StaffAccountView account, List<StaffBranchResponse> branchResponses) {
        return !StaffRole.of(account.role().code()).isBranchRole()
                || branchResponses.stream().anyMatch(StaffBranchResponse::active);
    }

    private static StaffRoleResponse role(StaffAccountView account) {
        return new StaffRoleResponse(
                account.role().code(), account.role().name(), account.role().scope());
    }

    private Map<Long, Branch> branchesOf(long organizationId) {
        return branches.findAllByOrganizationIdOrderByCodeAsc(organizationId).stream()
                .collect(Collectors.toMap(b -> Objects.requireNonNull(b.getId()), b -> b));
    }

    private Map<Long, Set<Long>> assignmentsOf(long organizationId) {
        Map<Long, Set<Long>> result = new java.util.HashMap<>();
        for (Branch branch : branches.findAllByOrganizationIdOrderByCodeAsc(organizationId)) {
            for (StaffBranchAssignment a :
                    assignments.findAllByOrganizationIdAndBranchId(organizationId, branch.getId())) {
                result.computeIfAbsent(a.getStaffUserId(), k -> new HashSet<>()).add(a.getBranchId());
            }
        }
        return result;
    }

    private Branch branch(long organizationId, long branchId) {
        return branches.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(StaffManagementService::invalidAssignment);
    }

    private StaffAccountView reload(long staffId) {
        return accounts.find(staffId).orElseThrow(() -> notFound(staffId));
    }

    private static Map<String, @Nullable Object> profile(StaffAccountView account) {
        Map<String, @Nullable Object> profile = new LinkedHashMap<>();
        profile.put("fullName", account.fullName());
        profile.put("email", account.email());
        return profile;
    }

    private static Comparator<StaffAccountView> comparator(Sort sort) {
        Comparator<StaffAccountView> comparator = null;
        for (Sort.Order order : sort) {
            if (!SORTABLE.contains(order.getProperty())) {
                throw ValidationException.of("sort", "must be one of createdAt, fullName, lastLoginAt, username");
            }
            Comparator<StaffAccountView> next = switch (order.getProperty()) {
                case "username" -> Comparator.comparing(StaffAccountView::username);
                case "createdAt" -> Comparator.comparing(StaffAccountView::createdAt);
                case "lastLoginAt" ->
                    Comparator.comparing(
                            StaffAccountView::lastLoginAt, Comparator.nullsFirst(Comparator.naturalOrder()));
                default -> Comparator.comparing(StaffAccountView::fullName, String.CASE_INSENSITIVE_ORDER);
            };
            next = order.isAscending() ? next : next.reversed();
            comparator = comparator == null ? next : comparator.thenComparing(next);
        }
        return comparator != null
                ? comparator.thenComparing(StaffAccountView::id)
                : Comparator.comparing(StaffAccountView::fullName, String.CASE_INSENSITIVE_ORDER);
    }

    private static String withReason(String text, @Nullable String reason) {
        return reason == null || reason.isBlank() ? text : text + ": " + reason.trim();
    }

    private static BusinessRuleException invalidAssignment() {
        return new BusinessRuleException(
                OrganizationErrorCode.INVALID_BRANCH_ASSIGNMENT,
                "Branch managers and staff need at least one active branch of this organization; organization admins"
                        + " have none.");
    }

    private static ResourceNotFoundException notFound(long staffId) {
        return new ResourceNotFoundException("Staff member", staffId);
    }
}
