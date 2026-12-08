package com.bakeflow.catalog.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.api.dto.CostRequest;
import com.bakeflow.catalog.api.dto.CostResponse;
import com.bakeflow.catalog.api.dto.PriceRequest;
import com.bakeflow.catalog.api.dto.PriceResponse;
import com.bakeflow.catalog.domain.InstantPeriod;
import com.bakeflow.catalog.domain.Periods;
import com.bakeflow.catalog.domain.ProductVariant;
import com.bakeflow.catalog.domain.VariantCost;
import com.bakeflow.catalog.domain.VariantPrice;
import com.bakeflow.catalog.infrastructure.persistence.ProductVariantRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantCostRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import com.bakeflow.shared.error.ResourceNotFoundException;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Selling prices (FR-ADM-06, ADR-014) and standard costs (FR-ADM-08, ADR-057) as contiguous timelines (ADR-056):
 * the variant row is locked, the history is read with a locking read, the latest period is closed and the new one
 * opened in one transaction. Costs are returned only by the cost methods.
 */
@Service
public class PricingService {

    private final ProductVariantRepository variants;
    private final VariantPriceRepository prices;
    private final VariantCostRepository costs;
    private final CatalogScope scope;
    private final AuditRecorder audit;
    private final Clock clock;

    public PricingService(
            ProductVariantRepository variants,
            VariantPriceRepository prices,
            VariantCostRepository costs,
            CatalogScope scope,
            AuditRecorder audit,
            Clock clock) {
        this.variants = variants;
        this.prices = prices;
        this.costs = costs;
        this.scope = scope;
        this.audit = audit;
        this.clock = clock;
    }

    // ---------- prices ----------

    @Transactional(readOnly = true)
    public List<PriceResponse> prices(AuthenticatedStaff caller, long variantId) {
        long organizationId = scope.organizationOf(caller);
        requireVariant(organizationId, variantId);
        Instant now = clock.instant();
        return prices.findAllByOrganizationIdAndVariantIdOrderByEffectiveFromDesc(organizationId, variantId).stream()
                .map(p -> CatalogViews.price(p, now))
                .toList();
    }

    @Transactional
    public PriceResponse schedulePrice(AuthenticatedStaff caller, long variantId, PriceRequest request) {
        long organizationId = scope.organizationOf(caller);
        VariantPrice created = schedule(
                organizationId,
                variantId,
                request.effectiveFrom(),
                id -> prices.findHistoryForUpdate(organizationId, id),
                prices::save,
                (variant, start) -> VariantPrice.open(organizationId, variant, request.amount(), start),
                "VARIANT_PRICE_SCHEDULED",
                "VARIANT_PRICE",
                "Price");
        return CatalogViews.price(created, clock.instant());
    }

    @Transactional
    public void cancelPrice(AuthenticatedStaff caller, long variantId, long priceId) {
        long organizationId = scope.organizationOf(caller);
        cancel(
                organizationId,
                variantId,
                priceId,
                id -> prices.findHistoryForUpdate(organizationId, id),
                prices::save,
                prices::delete,
                "VARIANT_PRICE_CANCELLED",
                "VARIANT_PRICE",
                "Price");
    }

    // ---------- costs (confidential, ADR-057) ----------

    @Transactional(readOnly = true)
    public List<CostResponse> costs(AuthenticatedStaff caller, long variantId) {
        long organizationId = scope.organizationOf(caller);
        requireVariant(organizationId, variantId);
        Instant now = clock.instant();
        return costs.findAllByOrganizationIdAndVariantIdOrderByEffectiveFromDesc(organizationId, variantId).stream()
                .map(c -> CatalogViews.cost(c, now))
                .toList();
    }

    @Transactional
    public CostResponse scheduleCost(AuthenticatedStaff caller, long variantId, CostRequest request) {
        long organizationId = scope.organizationOf(caller);
        VariantCost created = schedule(
                organizationId,
                variantId,
                request.effectiveFrom(),
                id -> costs.findHistoryForUpdate(organizationId, id),
                costs::save,
                (variant, start) -> VariantCost.open(organizationId, variant, request.amount(), start),
                "VARIANT_COST_SCHEDULED",
                "VARIANT_COST",
                "Standard cost");
        return CatalogViews.cost(created, clock.instant());
    }

    @Transactional
    public void cancelCost(AuthenticatedStaff caller, long variantId, long costId) {
        long organizationId = scope.organizationOf(caller);
        cancel(
                organizationId,
                variantId,
                costId,
                id -> costs.findHistoryForUpdate(organizationId, id),
                costs::save,
                costs::delete,
                "VARIANT_COST_CANCELLED",
                "VARIANT_COST",
                "Standard cost");
    }

    // ---------- timeline ----------

    @SuppressWarnings("java:S107")
    private <P extends InstantPeriod> P schedule(
            long organizationId,
            long variantId,
            @Nullable Instant requestedStart,
            Function<Long, List<P>> lockedHistory,
            Function<P, P> save,
            BiFunction<Long, Instant, P> open,
            String action,
            String entityType,
            String label) {
        ProductVariant variant = lockVariant(organizationId, variantId);
        Instant now = clock.instant();
        Instant start = Periods.startOrNow(requestedStart, now);
        List<P> history = lockedHistory.apply(variantId); // locking read after the variant lock (ADR-056)
        P latest = history.isEmpty() ? null : history.getFirst();
        Periods.requireNewStart(
                start, now.minus(Periods.CLOCK_TOLERANCE), latest == null ? null : latest.getEffectiveFrom());
        Map<String, @Nullable Object> before = new LinkedHashMap<>();
        if (latest != null) {
            before.put("previousAmount", latest.getAmount().toPlainString());
            before.put(
                    "previousEffectiveTo",
                    latest.getEffectiveTo() == null
                            ? null
                            : latest.getEffectiveTo().toString());
            latest.closeAt(start);
            save.apply(latest);
        }
        P created = save.apply(open.apply(variantId, start));
        audit.record(AuditEntryRequest.of(action, entityType, created.getId())
                .withScope(organizationId, null)
                .withChange(
                        before.isEmpty() ? null : before,
                        Map.of(
                                "sku", variant.getSku(),
                                "amount", created.getAmount().toPlainString(),
                                "effectiveFrom", created.getEffectiveFrom().toString()))
                .withSummary(label + " " + created.getAmount().toPlainString() + " for " + variant.getSku() + " from "
                        + created.getEffectiveFrom()));
        return created;
    }

    @SuppressWarnings("java:S107")
    private <P extends InstantPeriod> void cancel(
            long organizationId,
            long variantId,
            long periodId,
            Function<Long, List<P>> lockedHistory,
            Function<P, P> save,
            Consumer<P> delete,
            String action,
            String entityType,
            String label) {
        ProductVariant variant = lockVariant(organizationId, variantId);
        List<P> history = lockedHistory.apply(variantId);
        P target = history.stream()
                .filter(p -> p.getId().equals(periodId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException(label, periodId));
        Periods.requireCancellable(history.getFirst() == target, target.getEffectiveFrom(), clock.instant());
        delete.accept(target);
        if (history.size() > 1) {
            P previous = history.get(1);
            previous.reopen();
            save.apply(previous);
        }
        BigDecimal amount = target.getAmount();
        audit.record(AuditEntryRequest.of(action, entityType, periodId)
                .withScope(organizationId, null)
                .withChange(
                        Map.of(
                                "sku", variant.getSku(),
                                "amount", amount.toPlainString(),
                                "effectiveFrom", target.getEffectiveFrom().toString()),
                        null)
                .withSummary("Scheduled " + label.toLowerCase() + " for " + variant.getSku() + " cancelled"));
    }

    private ProductVariant lockVariant(long organizationId, long variantId) {
        return variants.findByIdAndOrganizationIdForUpdate(variantId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant", variantId));
    }

    private void requireVariant(long organizationId, long variantId) {
        if (variants.findByIdAndOrganizationId(variantId, organizationId).isEmpty()) {
            throw new ResourceNotFoundException("Variant", variantId);
        }
    }
}
