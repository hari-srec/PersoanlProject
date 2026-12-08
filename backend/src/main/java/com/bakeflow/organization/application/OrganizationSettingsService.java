package com.bakeflow.organization.application;

import com.bakeflow.audit.AuditChange;
import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.organization.NoShowRefundPolicy;
import com.bakeflow.organization.OrganizationSettings;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.organization.api.dto.OrganizationSettingsResponse;
import com.bakeflow.organization.api.dto.OrganizationSettingsUpdateRequest;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.domain.OrganizationSetting;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.error.ValidationException;
import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Organization settings (FR-ADM-16, ADR-044): own-organization endpoints and the published read API. */
@Service
public class OrganizationSettingsService implements OrganizationSettingsApi {

    static final String PERCENT_REQUIRED = "is required for a partial refund";
    static final String PERCENT_NOT_ALLOWED = "must be null unless the policy is PARTIAL_REFUND";

    private final OrganizationSettingRepository settings;
    private final OwnOrganization ownOrganization;
    private final OrganizationMapper mapper;
    private final AuditRecorder audit;

    public OrganizationSettingsService(
            OrganizationSettingRepository settings,
            OwnOrganization ownOrganization,
            OrganizationMapper mapper,
            AuditRecorder audit) {
        this.settings = settings;
        this.ownOrganization = ownOrganization;
        this.mapper = mapper;
        this.audit = audit;
    }

    @Override
    @Transactional(readOnly = true)
    public OrganizationSettings settingsOf(long organizationId) {
        return mapper.toSettings(find(organizationId));
    }

    @Transactional(readOnly = true)
    public OrganizationSettingsResponse getOwn(AuthenticatedStaff caller) {
        Organization organization = ownOrganization.requireActive(caller);
        return mapper.toResponse(find(Objects.requireNonNull(organization.getId())));
    }

    /** Replaces all settings; audits only the fields that changed. */
    @Transactional
    public OrganizationSettingsResponse updateOwn(
            AuthenticatedStaff caller, OrganizationSettingsUpdateRequest request) {
        Organization organization = ownOrganization.requireActive(caller);
        long organizationId = Objects.requireNonNull(organization.getId());
        OrganizationSetting setting = find(organizationId);
        StaleVersionException.requireVersion(setting.getVersion(), request.version());
        validatePercent(request.noShowRefundPolicy(), request.noShowRefundPercent());

        Map<String, @Nullable Object> before = snapshot(setting);
        setting.update(
                request.adjustmentApprovalQtyThreshold(),
                request.adjustmentApprovalValueThreshold(),
                request.checkoutReservationMinutes(),
                request.onlineSaleCutoffMinutes(),
                request.nearExpiryHours(),
                request.noShowRefundPolicy(),
                request.noShowRefundPercent());
        OrganizationSetting saved = settings.saveAndFlush(setting);
        AuditChange change = AuditChange.between(before, snapshot(saved));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("ORGANIZATION_SETTINGS_UPDATED", "ORGANIZATION_SETTING", saved.getId())
                    .withScope(organizationId, null)
                    .withChange(change.before(), change.after())
                    .withSummary("Settings updated: "
                            + String.join(", ", change.after().keySet())));
        }
        return mapper.toResponse(saved);
    }

    private static void validatePercent(NoShowRefundPolicy policy, @Nullable BigDecimal percent) {
        if (policy == NoShowRefundPolicy.PARTIAL_REFUND && percent == null) {
            throw ValidationException.of("noShowRefundPercent", PERCENT_REQUIRED);
        }
        if (policy != NoShowRefundPolicy.PARTIAL_REFUND && percent != null) {
            throw ValidationException.of("noShowRefundPercent", PERCENT_NOT_ALLOWED);
        }
    }

    private OrganizationSetting find(long organizationId) {
        return settings.findByOrganizationId(organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Organization settings", organizationId));
    }

    /** Decimals as plain strings so the audit JSON matches the API format and compares exactly. */
    private static Map<String, @Nullable Object> snapshot(OrganizationSetting setting) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("adjustmentApprovalQtyThreshold", setting.getAdjustmentApprovalQtyThreshold());
        snapshot.put(
                "adjustmentApprovalValueThreshold",
                setting.getAdjustmentApprovalValueThreshold().toPlainString());
        snapshot.put("checkoutReservationMinutes", setting.getCheckoutReservationMinutes());
        snapshot.put("onlineSaleCutoffMinutes", setting.getOnlineSaleCutoffMinutes());
        snapshot.put("nearExpiryHours", setting.getNearExpiryHours());
        snapshot.put("noShowRefundPolicy", setting.getNoShowRefundPolicy().name());
        BigDecimal percent = setting.getNoShowRefundPercent();
        snapshot.put("noShowRefundPercent", percent == null ? null : percent.toPlainString());
        return snapshot;
    }
}
