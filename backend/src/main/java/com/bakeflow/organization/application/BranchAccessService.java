package com.bakeflow.organization.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.AccessibleBranch;
import com.bakeflow.organization.BranchAccessApi;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.organization.domain.StaffBranchAssignment;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.StaffBranchAssignmentRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ForbiddenException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.security.BranchScopeGuard;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Implements branch access (ADR-048, branch-access-control.md §2–4) for the access-rule interceptor, the method
 * security annotations ({@code @branchAccess}) and other modules. All facts come from the database; a cache in the
 * current request's attributes avoids repeating the same queries within one request (interceptor + method security)
 * and nothing survives the request.
 */
@Service("branchAccess")
public class BranchAccessService implements BranchAccessApi, BranchScopeGuard {

    private static final Logger log = LoggerFactory.getLogger(BranchAccessService.class);
    private static final String CACHE_ATTRIBUTE = BranchAccessService.class.getName() + ".cache";

    static final String ACCESS_DENIED_DETAIL = "You are not assigned to this branch.";
    static final String BRANCH_INACTIVE_DETAIL =
            "This branch is inactive; changes are not possible until it is reactivated.";

    private final OrganizationRepository organizations;
    private final BranchRepository branches;
    private final StaffBranchAssignmentRepository assignments;

    public BranchAccessService(
            OrganizationRepository organizations,
            BranchRepository branches,
            StaffBranchAssignmentRepository assignments) {
        this.organizations = organizations;
        this.branches = branches;
        this.assignments = assignments;
    }

    /** What the database says about one branch for the current caller. */
    private record BranchFacts(boolean exists, boolean active, boolean assigned) {}

    /** Per-request cache: organization status and branch facts of the current caller. */
    private static final class RequestCache {
        @Nullable
        Boolean organizationActive;

        final Map<Long, BranchFacts> branches = new HashMap<>();
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canRead(long branchId) {
        check(branchId, false);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean canWrite(long branchId) {
        check(branchId, true);
        return true;
    }

    @Override
    @Transactional(readOnly = true)
    public void requireAccess(long branchId) {
        check(branchId, false);
    }

    @Override
    @Transactional(readOnly = true)
    public void checkRead(long branchId) {
        check(branchId, false);
    }

    @Override
    @Transactional(readOnly = true)
    public void checkWrite(long branchId) {
        check(branchId, true);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AccessibleBranch> accessibleBranches() {
        AuthenticatedStaff caller = CurrentCaller.require();
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            return List.of();
        }
        requireActiveOrganization(caller, organizationId, cache());
        List<Branch> visible;
        if (CurrentCaller.ORG_ADMIN.equals(caller.roleCode())) {
            visible = branches.findAllByOrganizationIdOrderByCodeAsc(organizationId);
        } else {
            List<Long> assigned =
                    assignments.findAllByOrganizationIdAndStaffUserId(organizationId, caller.staffUserId()).stream()
                            .map(StaffBranchAssignment::getBranchId)
                            .toList();
            visible = assigned.isEmpty()
                    ? List.of()
                    : branches.findAllByOrganizationIdAndIdIn(organizationId, assigned).stream()
                            .filter(Branch::isActive)
                            .toList();
        }
        return visible.stream()
                .map(b ->
                        new AccessibleBranch(Objects.requireNonNull(b.getId()), b.getCode(), b.getName(), b.isActive()))
                .sorted(Comparator.comparing(AccessibleBranch::code))
                .toList();
    }

    private void check(long branchId, boolean write) {
        AuthenticatedStaff caller = CurrentCaller.require();
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            deny(caller, branchId, "no organization (SUPER_ADMIN)");
            throw new ResourceNotFoundException("Branch", branchId); // platform staff use /platform/…
        }
        RequestCache cache = cache();
        requireActiveOrganization(caller, organizationId, cache);
        BranchFacts facts = cache.branches.computeIfAbsent(branchId, id -> load(caller, organizationId, id));
        if (!facts.exists()) {
            deny(caller, branchId, "unknown or another organization's branch");
            throw new ResourceNotFoundException("Branch", branchId);
        }
        boolean orgAdmin = CurrentCaller.ORG_ADMIN.equals(caller.roleCode());
        if (!orgAdmin && (!facts.assigned() || !facts.active())) {
            deny(caller, branchId, facts.assigned() ? "branch inactive" : "not assigned");
            throw new ForbiddenException(OrganizationErrorCode.BRANCH_ACCESS_DENIED, ACCESS_DENIED_DETAIL);
        }
        if (write && !facts.active()) {
            deny(caller, branchId, "write to inactive branch");
            throw new BusinessRuleException(OrganizationErrorCode.BRANCH_INACTIVE, BRANCH_INACTIVE_DETAIL);
        }
    }

    private BranchFacts load(AuthenticatedStaff caller, long organizationId, long branchId) {
        Optional<Branch> branch = branches.findByIdAndOrganizationId(branchId, organizationId);
        if (branch.isEmpty()) {
            return new BranchFacts(false, false, false);
        }
        boolean assigned = CurrentCaller.ORG_ADMIN.equals(caller.roleCode())
                || assignments.existsByOrganizationIdAndStaffUserIdAndBranchId(
                        organizationId, caller.staffUserId(), branchId);
        return new BranchFacts(true, branch.get().isActive(), assigned);
    }

    private void requireActiveOrganization(AuthenticatedStaff caller, long organizationId, RequestCache cache) {
        if (cache.organizationActive == null) {
            cache.organizationActive = organizations
                    .findById(organizationId)
                    .map(o -> o.isActive())
                    .orElse(false);
        }
        if (!cache.organizationActive) {
            log.info("Organization inactive: staff {} organization {}", caller.staffUserId(), organizationId);
            throw new ForbiddenException(OrganizationErrorCode.INACTIVE, OwnOrganization.INACTIVE_DETAIL);
        }
    }

    /** Denied scope checks are logged for investigation (branch-access-control.md §5); MDC has the correlation ID. */
    private static void deny(AuthenticatedStaff caller, long branchId, String reason) {
        log.info(
                "Branch access denied: staff {} organization {} branch {} ({})",
                caller.staffUserId(),
                caller.organizationId(),
                branchId,
                reason);
    }

    /** The cache of the current request, or a fresh one when there is no request (for example a scheduled job). */
    private static RequestCache cache() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return new RequestCache();
        }
        Object cached = attributes.getAttribute(CACHE_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (cached instanceof RequestCache cache) {
            return cache;
        }
        RequestCache cache = new RequestCache();
        attributes.setAttribute(CACHE_ATTRIBUTE, cache, RequestAttributes.SCOPE_REQUEST);
        return cache;
    }
}
