package com.bakeflow.organization.application;

import com.bakeflow.audit.AuditChange;
import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.auth.StaffAccountApi;
import com.bakeflow.organization.api.dto.AddressRequest;
import com.bakeflow.organization.api.dto.OrganizationRequest;
import com.bakeflow.organization.api.dto.OrganizationResponse;
import com.bakeflow.organization.api.dto.OrganizationUpdateRequest;
import com.bakeflow.organization.domain.Gstin;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationErrorCode;
import com.bakeflow.organization.domain.OrganizationSetting;
import com.bakeflow.organization.domain.PostalAddress;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.SharedErrorCode;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.error.ValidationException;
import com.bakeflow.shared.web.PageResponse;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organizations: platform management (SUPER_ADMIN) and the own organization profile (organization-api.md). */
@Service
public class OrganizationService {

    static final Set<String> SORTABLE = Set.of("displayName", "legalName", "createdAt", "updatedAt");
    static final String GSTIN_INVALID = "is not a valid Tamil Nadu GSTIN";
    static final String GSTIN_TAKEN_DETAIL = "This GSTIN is already registered for another organization.";
    private static final String ORGANIZATION = "ORGANIZATION";

    private final OrganizationRepository organizations;
    private final OrganizationSettingRepository settings;
    private final OwnOrganization ownOrganization;
    private final StaffAccountApi staffAccounts;
    private final OrganizationMapper mapper;
    private final AuditRecorder audit;

    public OrganizationService(
            OrganizationRepository organizations,
            OrganizationSettingRepository settings,
            OwnOrganization ownOrganization,
            StaffAccountApi staffAccounts,
            OrganizationMapper mapper,
            AuditRecorder audit) {
        this.organizations = organizations;
        this.settings = settings;
        this.ownOrganization = ownOrganization;
        this.staffAccounts = staffAccounts;
        this.mapper = mapper;
        this.audit = audit;
    }

    // ---------- platform (SUPER_ADMIN) ----------

    @Transactional(readOnly = true)
    public PageResponse<OrganizationResponse> list(@Nullable Boolean active, Pageable pageable) {
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE.contains(order.getProperty())) {
                throw ValidationException.of(
                        "sort",
                        "must be one of "
                                + String.join(", ", SORTABLE.stream().sorted().toList()));
            }
        }
        Page<Organization> page =
                active == null ? organizations.findAll(pageable) : organizations.findAllByActive(active, pageable);
        return PageResponse.of(page, mapper::toResponse);
    }

    @Transactional(readOnly = true)
    public OrganizationResponse get(long organizationId) {
        return mapper.toResponse(find(organizationId));
    }

    /** Creates an active organization and its settings row with defaults (ADR-044). */
    @Transactional
    public OrganizationResponse create(OrganizationRequest request) {
        Gstin gstin = parseGstin(request.gstin());
        if (organizations.existsByGstin(gstin.value())) {
            throw new BusinessRuleException(OrganizationErrorCode.GSTIN_TAKEN, GSTIN_TAKEN_DETAIL);
        }
        Organization organization = organizations.saveAndFlush(Organization.create(
                request.legalName(),
                request.displayName(),
                gstin,
                address(request.address()),
                request.phone(),
                request.email()));
        long organizationId = Objects.requireNonNull(organization.getId());
        settings.saveAndFlush(OrganizationSetting.defaultsFor(organizationId));
        audit.record(AuditEntryRequest.of("ORGANIZATION_CREATED", ORGANIZATION, organizationId)
                .withScope(organizationId, null)
                .withChange(null, snapshot(organization))
                .withSummary("Organization " + organization.getDisplayName() + " created"));
        return mapper.toResponse(organization);
    }

    @Transactional
    public OrganizationResponse update(long organizationId, OrganizationUpdateRequest request) {
        return mapper.toResponse(applyProfile(find(organizationId), request));
    }

    /**
     * Deactivates the organization and revokes every session of its staff; from then on their login and refresh fail
     * (ADR-050) and remaining access tokens get {@code 403 ORGANIZATION_INACTIVE}.
     */
    @Transactional
    public OrganizationResponse deactivate(long organizationId, long version) {
        Organization organization = findForUpdate(organizationId);
        StaleVersionException.requireVersion(organization.getVersion(), version);
        if (!organization.isActive()) {
            throw new BusinessRuleException(SharedErrorCode.CONFLICT, "The organization is already inactive.");
        }
        // The bulk revocation clears the persistence context, so revoke first and change a freshly loaded entity
        // (the row lock from findForUpdate is held until commit).
        int revoked = staffAccounts.revokeAllSessionsOfOrganization(organizationId);
        Organization locked = findForUpdate(organizationId);
        locked.deactivate();
        Organization saved = organizations.saveAndFlush(locked);
        audit.record(AuditEntryRequest.of("ORGANIZATION_DEACTIVATED", ORGANIZATION, organizationId)
                .withScope(organizationId, null)
                .withChange(Map.of("active", true), Map.of("active", false, "sessionsRevoked", revoked))
                .withSummary("Organization deactivated; " + revoked + " staff sessions revoked"));
        return mapper.toResponse(saved);
    }

    @Transactional
    public OrganizationResponse reactivate(long organizationId, long version) {
        Organization organization = findForUpdate(organizationId);
        StaleVersionException.requireVersion(organization.getVersion(), version);
        if (organization.isActive()) {
            throw new BusinessRuleException(SharedErrorCode.CONFLICT, "The organization is already active.");
        }
        organization.reactivate();
        Organization saved = organizations.saveAndFlush(organization);
        audit.record(AuditEntryRequest.of("ORGANIZATION_REACTIVATED", ORGANIZATION, organizationId)
                .withScope(organizationId, null)
                .withChange(Map.of("active", false), Map.of("active", true))
                .withSummary("Organization reactivated"));
        return mapper.toResponse(saved);
    }

    // ---------- own organization ----------

    @Transactional(readOnly = true)
    public OrganizationResponse getOwn(AuthenticatedStaff caller) {
        return mapper.toResponse(ownOrganization.requireActive(caller));
    }

    @Transactional
    public OrganizationResponse updateOwn(AuthenticatedStaff caller, OrganizationUpdateRequest request) {
        return mapper.toResponse(applyProfile(ownOrganization.requireActive(caller), request));
    }

    // ---------- helpers ----------

    private Organization applyProfile(Organization organization, OrganizationUpdateRequest request) {
        StaleVersionException.requireVersion(organization.getVersion(), request.version());
        long organizationId = Objects.requireNonNull(organization.getId());
        Gstin gstin = parseGstin(request.gstin());
        if (organizations.existsByGstinAndIdNot(gstin.value(), organizationId)) {
            throw new BusinessRuleException(OrganizationErrorCode.GSTIN_TAKEN, GSTIN_TAKEN_DETAIL);
        }
        Map<String, @Nullable Object> before = snapshot(organization);
        organization.updateProfile(
                request.legalName(),
                request.displayName(),
                address(request.address()),
                request.phone(),
                request.email());
        if (!gstin.equals(organization.getGstin())) {
            organization.changeGstin(gstin);
        }
        Organization saved = organizations.saveAndFlush(organization);
        AuditChange change = AuditChange.between(before, snapshot(saved));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("ORGANIZATION_UPDATED", ORGANIZATION, organizationId)
                    .withScope(organizationId, null)
                    .withChange(change.before(), change.after())
                    .withSummary("Organization profile updated: "
                            + String.join(", ", change.after().keySet())));
        }
        return saved;
    }

    private Organization find(long organizationId) {
        return organizations
                .findById(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
    }

    private Organization findForUpdate(long organizationId) {
        return organizations
                .findByIdForUpdate(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization", organizationId));
    }

    private static Gstin parseGstin(String raw) {
        try {
            return Gstin.of(raw);
        } catch (IllegalArgumentException e) {
            throw ValidationException.of("gstin", GSTIN_INVALID);
        }
    }

    private static PostalAddress address(AddressRequest request) {
        return new PostalAddress(request.line1(), request.line2(), request.city(), request.pincode());
    }

    /** Profile fields only (no secrets exist on this entity). */
    private static Map<String, @Nullable Object> snapshot(Organization organization) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("legalName", organization.getLegalName());
        snapshot.put("displayName", organization.getDisplayName());
        snapshot.put("gstin", organization.getGstin().value());
        PostalAddress address = organization.getAddress();
        snapshot.put("addressLine1", address.line1());
        snapshot.put("addressLine2", address.line2());
        snapshot.put("city", address.city());
        snapshot.put("pincode", address.pincode());
        snapshot.put("phone", organization.getPhone());
        snapshot.put("email", organization.getEmail());
        return snapshot;
    }
}
