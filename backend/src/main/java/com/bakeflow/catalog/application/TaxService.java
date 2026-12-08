package com.bakeflow.catalog.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.api.dto.GstRateRequest;
import com.bakeflow.catalog.api.dto.GstRateResponse;
import com.bakeflow.catalog.api.dto.HsnCodeCreateRequest;
import com.bakeflow.catalog.api.dto.HsnCodeResponse;
import com.bakeflow.catalog.api.dto.HsnCodeUpdateRequest;
import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.catalog.domain.GstRate;
import com.bakeflow.catalog.domain.HsnCode;
import com.bakeflow.catalog.domain.Periods;
import com.bakeflow.catalog.infrastructure.persistence.GstRateRepository;
import com.bakeflow.catalog.infrastructure.persistence.HsnCodeRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.time.BusinessTime;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * HSN codes and their GST rate history (ADR-006, ADR-056). Rates are data entered by the admin. Every rate change
 * locks the HSN row first, so concurrent changes are serialised and periods never overlap.
 */
@Service
public class TaxService {

    private static final String HSN_CODE = "HSN_CODE";
    private static final String GST_RATE = "GST_RATE";

    private final HsnCodeRepository hsnCodes;
    private final GstRateRepository rates;
    private final CatalogScope scope;
    private final AuditRecorder audit;
    private final Clock clock;

    public TaxService(
            HsnCodeRepository hsnCodes, GstRateRepository rates, CatalogScope scope, AuditRecorder audit, Clock clock) {
        this.hsnCodes = hsnCodes;
        this.rates = rates;
        this.scope = scope;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<HsnCodeResponse> list(AuthenticatedStaff caller) {
        long organizationId = scope.organizationOf(caller);
        return hsnCodes.findAllByOrganizationIdOrderByCodeAsc(organizationId).stream()
                .map(h -> response(organizationId, h))
                .toList();
    }

    @Transactional(readOnly = true)
    public HsnCodeResponse get(AuthenticatedStaff caller, long hsnCodeId) {
        long organizationId = scope.organizationOf(caller);
        return response(organizationId, find(organizationId, hsnCodeId));
    }

    @Transactional
    public HsnCodeResponse create(AuthenticatedStaff caller, HsnCodeCreateRequest request) {
        long organizationId = scope.organizationOf(caller);
        if (hsnCodes.existsByOrganizationIdAndCode(organizationId, request.code())) {
            throw new BusinessRuleException(
                    CatalogErrorCode.HSN_CODE_TAKEN, "HSN code " + request.code() + " is already defined.");
        }
        Periods.requireNewStart(request.effectiveFrom(), today(), null);
        HsnCode hsn = hsnCodes.saveAndFlush(HsnCode.create(organizationId, request.code(), request.description()));
        GstRate rate = rates.save(GstRate.open(organizationId, hsn.getId(), request.rate(), request.effectiveFrom()));
        audit.record(AuditEntryRequest.of("HSN_CODE_CREATED", HSN_CODE, hsn.getId())
                .withScope(organizationId, null)
                .withChange(
                        null,
                        Map.of(
                                "code", hsn.getCode(),
                                "description", hsn.getDescription(),
                                "rate", rate.getRate().toPlainString(),
                                "effectiveFrom", rate.getEffectiveFrom().toString()))
                .withSummary("HSN code " + hsn.getCode() + " created"));
        rates.flush();
        return response(organizationId, hsn);
    }

    @Transactional
    public HsnCodeResponse update(AuthenticatedStaff caller, long hsnCodeId, HsnCodeUpdateRequest request) {
        long organizationId = scope.organizationOf(caller);
        HsnCode hsn = find(organizationId, hsnCodeId);
        StaleVersionException.requireVersion(hsn.getVersion(), request.version());
        String before = hsn.getDescription();
        hsn.describe(request.description());
        HsnCode saved = hsnCodes.saveAndFlush(hsn);
        if (!before.equals(saved.getDescription())) {
            audit.record(AuditEntryRequest.of("HSN_CODE_UPDATED", HSN_CODE, hsnCodeId)
                    .withScope(organizationId, null)
                    .withChange(Map.of("description", before), Map.of("description", saved.getDescription()))
                    .withSummary("HSN code " + saved.getCode() + " description updated"));
        }
        return response(organizationId, saved);
    }

    /** Adds a rate from an IST date (today or later) and closes the previous period (ADR-056). */
    @Transactional
    public HsnCodeResponse scheduleRate(AuthenticatedStaff caller, long hsnCodeId, GstRateRequest request) {
        long organizationId = scope.organizationOf(caller);
        HsnCode hsn = hsnCodes.findByIdAndOrganizationIdForUpdate(hsnCodeId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("HSN code", hsnCodeId));
        List<GstRate> history =
                rates.findHistoryForUpdate(organizationId, hsnCodeId); // locking read after the HSN lock (ADR-056)
        GstRate latest = history.isEmpty() ? null : history.getFirst();
        Periods.requireNewStart(request.effectiveFrom(), today(), latest == null ? null : latest.getEffectiveFrom());
        Map<String, @Nullable Object> before = new LinkedHashMap<>();
        if (latest != null) {
            before.put("previousRate", latest.getRate().toPlainString());
            before.put(
                    "previousEffectiveTo",
                    latest.getEffectiveTo() == null
                            ? null
                            : latest.getEffectiveTo().toString());
            latest.closeAt(request.effectiveFrom());
            rates.save(latest);
        }
        GstRate rate = rates.save(GstRate.open(organizationId, hsnCodeId, request.rate(), request.effectiveFrom()));
        rates.flush();
        audit.record(AuditEntryRequest.of("GST_RATE_SCHEDULED", GST_RATE, rate.getId())
                .withScope(organizationId, null)
                .withChange(
                        before.isEmpty() ? null : before,
                        Map.of(
                                "hsnCode", hsn.getCode(),
                                "rate", rate.getRate().toPlainString(),
                                "effectiveFrom", rate.getEffectiveFrom().toString()))
                .withSummary("GST rate " + rate.getRate().toPlainString() + " % for HSN " + hsn.getCode() + " from "
                        + rate.getEffectiveFrom()));
        return response(organizationId, hsn);
    }

    /** Cancels the latest rate before its first day (ADR-056); the previous one becomes open-ended again. */
    @Transactional
    public HsnCodeResponse cancelRate(AuthenticatedStaff caller, long hsnCodeId, long rateId) {
        long organizationId = scope.organizationOf(caller);
        HsnCode hsn = hsnCodes.findByIdAndOrganizationIdForUpdate(hsnCodeId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("HSN code", hsnCodeId));
        List<GstRate> history =
                rates.findHistoryForUpdate(organizationId, hsnCodeId); // locking read after the HSN lock (ADR-056)
        GstRate target = history.stream()
                .filter(r -> r.getId().equals(rateId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("GST rate", rateId));
        Periods.requireCancellable(history.getFirst() == target, target.getEffectiveFrom(), today());
        rates.delete(target);
        if (history.size() > 1) {
            GstRate previous = history.get(1);
            previous.reopen();
            rates.save(previous);
        }
        rates.flush();
        audit.record(AuditEntryRequest.of("GST_RATE_CANCELLED", GST_RATE, rateId)
                .withScope(organizationId, null)
                .withChange(
                        Map.of(
                                "hsnCode", hsn.getCode(),
                                "rate", target.getRate().toPlainString(),
                                "effectiveFrom", target.getEffectiveFrom().toString()),
                        null)
                .withSummary("Scheduled GST rate for HSN " + hsn.getCode() + " cancelled"));
        return response(organizationId, hsn);
    }

    /** The rate in force on the IST business date of {@code at} (ADR-005, ADR-006). */
    @Transactional(readOnly = true)
    public Optional<GstRate> rateAt(long organizationId, long hsnCodeId, Instant at) {
        return rates.findInForceOn(organizationId, hsnCodeId, BusinessTime.businessDate(at));
    }

    HsnCode find(long organizationId, long hsnCodeId) {
        return hsnCodes.findByIdAndOrganizationId(hsnCodeId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("HSN code", hsnCodeId));
    }

    private LocalDate today() {
        return BusinessTime.today(clock);
    }

    HsnCodeResponse response(long organizationId, HsnCode hsn) {
        LocalDate today = today();
        List<GstRateResponse> history =
                rates.findAllByOrganizationIdAndHsnCodeIdOrderByEffectiveFromDesc(organizationId, hsn.getId()).stream()
                        .map(r -> rateResponse(r, today))
                        .toList();
        GstRateResponse current = history.stream()
                .filter(r -> r.status() == com.bakeflow.catalog.domain.PeriodStatus.CURRENT)
                .findFirst()
                .orElse(null);
        return new HsnCodeResponse(
                hsn.getId(),
                hsn.getCode(),
                hsn.getDescription(),
                current,
                history,
                hsn.getVersion(),
                Objects.requireNonNull(hsn.getCreatedAt()),
                Objects.requireNonNull(hsn.getUpdatedAt()));
    }

    static GstRateResponse rateResponse(GstRate r, LocalDate today) {
        return new GstRateResponse(
                r.getId(),
                r.getRate(),
                r.getEffectiveFrom(),
                r.getEffectiveTo(),
                Periods.status(r.getEffectiveFrom(), r.getEffectiveTo(), today));
    }
}
