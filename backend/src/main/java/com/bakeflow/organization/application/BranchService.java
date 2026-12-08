package com.bakeflow.organization.application;

import com.bakeflow.audit.AuditChange;
import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.BranchAccessApi;
import com.bakeflow.organization.api.dto.AddressRequest;
import com.bakeflow.organization.api.dto.BranchCreateRequest;
import com.bakeflow.organization.api.dto.BranchResponse;
import com.bakeflow.organization.api.dto.BranchSummaryResponse;
import com.bakeflow.organization.api.dto.BranchUpdateRequest;
import com.bakeflow.organization.api.dto.OpeningHoursDto;
import com.bakeflow.organization.api.dto.OpeningHoursRequest;
import com.bakeflow.organization.domain.Branch;
import com.bakeflow.organization.domain.DailyHours;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.organization.domain.PostalAddress;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.SharedErrorCode;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.error.ValidationException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import java.time.DayOfWeek;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Branches (branch-api.md). Branch scope of {@code /branches/{branchId}…} calls is already enforced before these
 * methods run (access-rule interceptor + method security); every look-up is still organization-scoped (ADR-049).
 */
@Service
public class BranchService {

    static final String ALL = "all";
    private static final String BRANCH = "BRANCH";

    private final BranchRepository branches;
    private final OrganizationRepository organizations;
    private final OwnOrganization ownOrganization;
    private final BranchAccessApi branchAccess;
    private final OrganizationMapper mapper;
    private final AuditRecorder audit;
    private final EntityManager entityManager;

    @SuppressWarnings("java:S107")
    public BranchService(
            BranchRepository branches,
            OrganizationRepository organizations,
            OwnOrganization ownOrganization,
            BranchAccessApi branchAccess,
            OrganizationMapper mapper,
            AuditRecorder audit,
            EntityManager entityManager) {
        this.branches = branches;
        this.organizations = organizations;
        this.ownOrganization = ownOrganization;
        this.branchAccess = branchAccess;
        this.mapper = mapper;
        this.audit = audit;
        this.entityManager = entityManager;
    }

    /**
     * ORG_ADMIN: branches of the organization filtered by {@code active} ({@code true} default, {@code false},
     * {@code all}); branch roles: assigned active branches ({@code active} ignored). Sorted by code.
     */
    @Transactional(readOnly = true)
    public List<BranchSummaryResponse> list(AuthenticatedStaff caller, @Nullable String active) {
        String filter = active == null ? "true" : active;
        if (!List.of("true", "false", ALL).contains(filter)) {
            throw ValidationException.of("active", "must be true, false or all");
        }
        boolean orgAdmin = CurrentCaller.ORG_ADMIN.equals(caller.roleCode());
        return branchAccess.accessibleBranches().stream()
                .filter(b -> !orgAdmin || ALL.equals(filter) || b.active() == Boolean.parseBoolean(filter))
                .map(mapper::toSummary)
                .toList();
    }

    @Transactional
    public BranchResponse create(AuthenticatedStaff caller, BranchCreateRequest request) {
        Organization organization = ownOrganization.requireActive(caller);
        long organizationId = Objects.requireNonNull(organization.getId());
        if (branches.existsByOrganizationIdAndCode(organizationId, request.code())) {
            throw new BusinessRuleException(
                    OrganizationErrorCode.BRANCH_CODE_TAKEN,
                    "Branch code " + request.code()
                            + " is already used in this organization (codes are never reused).");
        }
        requireNameFree(organizationId, request.name(), null);
        List<DailyHours> hours = request.openingHours() == null ? null : toWeek(request.openingHours());
        Branch branch = branches.saveAndFlush(Branch.create(
                organizationId,
                request.code(),
                request.name(),
                address(request.address()),
                request.phone(),
                request.hasPickup() == null || request.hasPickup(),
                request.hasDelivery() != null && request.hasDelivery(),
                hours));
        long branchId = Objects.requireNonNull(branch.getId());
        Map<String, @Nullable Object> after = snapshot(branch);
        after.put("openingHours", hoursSnapshot(branch.getOpeningHours()));
        audit.record(AuditEntryRequest.of("BRANCH_CREATED", BRANCH, branchId)
                .withScope(organizationId, branchId)
                .withChange(null, after)
                .withSummary("Branch " + branch.getCode() + " (" + branch.getName() + ") created"));
        return mapper.toResponse(branch);
    }

    @Transactional(readOnly = true)
    public BranchResponse get(AuthenticatedStaff caller, long branchId) {
        return mapper.toResponse(find(caller, branchId));
    }

    @Transactional
    public BranchResponse update(AuthenticatedStaff caller, long branchId, BranchUpdateRequest request) {
        Branch branch = find(caller, branchId);
        StaleVersionException.requireVersion(branch.getVersion(), request.version());
        requireNameFree(branch.getOrganizationId(), request.name(), branchId);
        Map<String, @Nullable Object> before = snapshot(branch);
        branch.updateDetails(
                request.name(),
                address(request.address()),
                request.phone(),
                request.hasPickup(),
                request.hasDelivery());
        Branch saved = branches.saveAndFlush(branch);
        AuditChange change = AuditChange.between(before, snapshot(saved));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("BRANCH_UPDATED", BRANCH, branchId)
                    .withScope(saved.getOrganizationId(), branchId)
                    .withChange(change.before(), change.after())
                    .withSummary("Branch " + saved.getCode() + " updated: "
                            + String.join(", ", change.after().keySet())));
        }
        return mapper.toResponse(saved);
    }

    /** Replaces the weekly schedule in place; the branch version increases so concurrent edits are detected. */
    @Transactional
    public BranchResponse replaceOpeningHours(AuthenticatedStaff caller, long branchId, OpeningHoursRequest request) {
        Branch branch = find(caller, branchId);
        StaleVersionException.requireVersion(branch.getVersion(), request.version());
        List<DailyHours> week = toWeek(request.openingHours());
        Map<String, @Nullable Object> before = hoursSnapshot(branch.getOpeningHours());
        branch.replaceOpeningHours(week);
        Map<String, @Nullable Object> afterHours = hoursSnapshot(branch.getOpeningHours());
        AuditChange change = AuditChange.between(before, afterHours);
        if (!change.isEmpty()) {
            // the rows are children: bump the branch's own version explicitly (immediately, so the response has it)
            entityManager.lock(branch, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
            audit.record(AuditEntryRequest.of("BRANCH_OPENING_HOURS_UPDATED", BRANCH, branchId)
                    .withScope(branch.getOrganizationId(), branchId)
                    .withChange(change.before(), change.after())
                    .withSummary("Opening hours of " + branch.getCode() + " updated"));
        }
        return mapper.toResponse(branches.saveAndFlush(branch));
    }

    /** Deactivation keeps staff assignments, so reactivation restores access (branch-api.md). */
    @Transactional
    public BranchResponse deactivate(AuthenticatedStaff caller, long branchId, long version) {
        Branch branch = find(caller, branchId);
        StaleVersionException.requireVersion(branch.getVersion(), version);
        if (!branch.isActive()) {
            throw new BusinessRuleException(
                    OrganizationErrorCode.BRANCH_INACTIVE, BranchAccessService.BRANCH_INACTIVE_DETAIL);
        }
        branch.deactivate();
        Branch saved = branches.saveAndFlush(branch);
        audit.record(AuditEntryRequest.of("BRANCH_DEACTIVATED", BRANCH, branchId)
                .withScope(saved.getOrganizationId(), branchId)
                .withChange(Map.of("active", true), Map.of("active", false))
                .withSummary("Branch " + saved.getCode() + " deactivated"));
        return mapper.toResponse(saved);
    }

    @Transactional
    public BranchResponse reactivate(AuthenticatedStaff caller, long branchId, long version) {
        Branch branch = find(caller, branchId);
        StaleVersionException.requireVersion(branch.getVersion(), version);
        if (branch.isActive()) {
            throw new BusinessRuleException(SharedErrorCode.CONFLICT, "The branch is already active.");
        }
        branch.reactivate();
        Branch saved = branches.saveAndFlush(branch);
        audit.record(AuditEntryRequest.of("BRANCH_REACTIVATED", BRANCH, branchId)
                .withScope(saved.getOrganizationId(), branchId)
                .withChange(Map.of("active", false), Map.of("active", true))
                .withSummary("Branch " + saved.getCode() + " reactivated"));
        return mapper.toResponse(saved);
    }

    /** SUPER_ADMIN support view: all branches of an organization, read-only. */
    @Transactional(readOnly = true)
    public List<BranchResponse> listOfOrganization(long organizationId) {
        if (organizations.findById(organizationId).isEmpty()) {
            throw new ResourceNotFoundException("Organization", organizationId);
        }
        return branches.findAllByOrganizationIdOrderByCodeAsc(organizationId).stream()
                .map(mapper::toResponse)
                .toList();
    }

    // ---------- helpers ----------

    private Branch find(AuthenticatedStaff caller, long branchId) {
        Long organizationId = caller.organizationId();
        if (organizationId == null) {
            throw new ResourceNotFoundException("Branch", branchId);
        }
        return branches.findByIdAndOrganizationId(branchId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Branch", branchId));
    }

    private void requireNameFree(long organizationId, String name, @Nullable Long exceptBranchId) {
        String trimmed = name.trim();
        boolean taken = exceptBranchId == null
                ? branches.existsByOrganizationIdAndName(organizationId, trimmed)
                : branches.existsByOrganizationIdAndNameAndIdNot(organizationId, trimmed, exceptBranchId);
        if (taken) {
            throw new BusinessRuleException(
                    OrganizationErrorCode.BRANCH_NAME_TAKEN, "A branch named " + trimmed + " already exists.");
        }
    }

    /** Converts and validates a schedule; domain rule violations become a field error on {@code openingHours}. */
    private static List<DailyHours> toWeek(List<OpeningHoursDto> entries) {
        try {
            return Branch.requireFullWeek(entries.stream()
                    .map(e -> new DailyHours(DayOfWeek.of(e.dayOfWeek()), e.closed(), e.opensAt(), e.closesAt()))
                    .toList());
        } catch (IllegalArgumentException | java.time.DateTimeException e) {
            throw ValidationException.of("openingHours", e.getMessage());
        }
    }

    private static PostalAddress address(AddressRequest request) {
        return new PostalAddress(request.line1(), request.line2(), request.city(), request.pincode());
    }

    private static Map<String, @Nullable Object> snapshot(Branch branch) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("code", branch.getCode());
        snapshot.put("name", branch.getName());
        PostalAddress address = branch.getAddress();
        snapshot.put("addressLine1", address.line1());
        snapshot.put("addressLine2", address.line2());
        snapshot.put("city", address.city());
        snapshot.put("pincode", address.pincode());
        snapshot.put("phone", branch.getPhone());
        snapshot.put("hasPickup", branch.hasPickup());
        snapshot.put("hasDelivery", branch.hasDelivery());
        return snapshot;
    }

    /** {@code {"MONDAY": "07:00-21:00", "SUNDAY": "CLOSED", …}} so the audit shows only the days that changed. */
    private static Map<String, @Nullable Object> hoursSnapshot(List<DailyHours> week) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        for (DailyHours day : week) {
            snapshot.put(day.day().name(), day.closed() ? "CLOSED" : day.opensAt() + "-" + day.closesAt());
        }
        return snapshot;
    }
}
