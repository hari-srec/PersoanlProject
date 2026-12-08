package com.bakeflow.inventory.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.MovementResponse;
import com.bakeflow.inventory.api.dto.StockSummaryResponse;
import com.bakeflow.inventory.domain.BatchStatus;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.inventory.infrastructure.persistence.StockMovementRepository;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.web.PageResponse;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read views of a branch's stock (FR-BR-06, FR-BR-07, inventory-api.md §4–5). Branch scope is enforced before these
 * methods run (ADR-048); every query is organization-scoped. "Expired" is derived from {@code expires_at} (ADR-013).
 */
@Service
public class StockViewService {

    private final InventoryBatchRepository batches;
    private final StockMovementRepository movements;
    private final InventoryScope scope;
    private final InventoryViews views;
    private final CatalogApi catalog;
    private final OrganizationSettingsApi settings;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public StockViewService(
            InventoryBatchRepository batches,
            StockMovementRepository movements,
            InventoryScope scope,
            InventoryViews views,
            CatalogApi catalog,
            OrganizationSettingsApi settings,
            Clock clock) {
        this.batches = batches;
        this.movements = movements;
        this.scope = scope;
        this.views = views;
        this.catalog = catalog;
        this.settings = settings;
        this.clock = clock;
    }

    /** One row per variant with open batches, sorted by product and variant name. */
    @Transactional(readOnly = true)
    public List<StockSummaryResponse> stock(AuthenticatedStaff caller, long branchId) {
        long organizationId = scope.organizationOf(caller);
        Instant now = clock.instant();
        Instant onlineLimit = onlineLimit(organizationId, now);
        Map<Long, List<InventoryBatch>> byVariant = batches.findOpenByBranch(organizationId, branchId).stream()
                .collect(Collectors.groupingBy(InventoryBatch::getVariantId));
        Map<Long, VariantInfo> labels = views.labels(organizationId, byVariant.keySet());
        return byVariant.entrySet().stream()
                .map(e -> summary(labels.get(e.getKey()), e.getValue(), now, onlineLimit))
                .sorted(Comparator.comparing(StockSummaryResponse::productName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(StockSummaryResponse::variantName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(StockSummaryResponse::variantId))
                .toList();
    }

    /** Batches of one variant at the branch in FEFO order; {@code includeClosed} adds DEPLETED batches. */
    @Transactional(readOnly = true)
    public List<BatchResponse> batches(
            AuthenticatedStaff caller, long branchId, long variantId, boolean includeClosed) {
        long organizationId = scope.organizationOf(caller);
        VariantInfo variant = catalog.variantInfo(organizationId, variantId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant", variantId));
        Instant now = clock.instant();
        Instant onlineLimit = onlineLimit(organizationId, now);
        return batches
                .findAllByOrganizationIdAndBranchIdAndVariantIdOrderByExpiresAtAscIdAsc(
                        organizationId, branchId, variantId)
                .stream()
                .filter(b -> includeClosed || b.getStatus() != BatchStatus.DEPLETED)
                .map(b -> InventoryViews.batch(b, variant, now, onlineLimit))
                .toList();
    }

    /** Batches with stock expiring within {@code withinHours} (already expired ones included), soonest first. */
    @Transactional(readOnly = true)
    public List<BatchResponse> expiring(AuthenticatedStaff caller, long branchId, int withinHours) {
        long organizationId = scope.organizationOf(caller);
        Instant now = clock.instant();
        Instant onlineLimit = onlineLimit(organizationId, now);
        List<InventoryBatch> expiring =
                batches.findExpiringBy(organizationId, branchId, now.plus(Duration.ofHours(withinHours)));
        Map<Long, VariantInfo> labels = views.labels(
                organizationId,
                expiring.stream().map(InventoryBatch::getVariantId).collect(Collectors.toSet()));
        return expiring.stream()
                .map(b -> InventoryViews.batch(b, labels.get(b.getVariantId()), now, onlineLimit))
                .toList();
    }

    /** Ledger rows of the branch, newest first, with optional filters ({@code to} exclusive). */
    @Transactional(readOnly = true)
    @SuppressWarnings("java:S107")
    public PageResponse<MovementResponse> movements(
            AuthenticatedStaff caller,
            long branchId,
            @Nullable Long variantId,
            @Nullable Long batchId,
            @Nullable MovementKind type,
            @Nullable Instant from,
            @Nullable Instant to,
            int page,
            int size) {
        long organizationId = scope.organizationOf(caller);
        Page<StockMovement> result = movements.search(
                organizationId, branchId, variantId, batchId, type, from, to, PageRequest.of(page, size));
        Set<Long> batchIds = new HashSet<>();
        Set<Long> variantIds = new HashSet<>();
        result.forEach(m -> {
            batchIds.add(m.getBatchId());
            variantIds.add(m.getVariantId());
        });
        Map<Long, String> numbers = batchIds.isEmpty()
                ? Map.of()
                : batches.findAllByOrganizationIdAndIdIn(organizationId, batchIds).stream()
                        .collect(Collectors.toMap(InventoryBatch::getId, InventoryBatch::getBatchNumber));
        Map<Long, VariantInfo> labels = views.labels(organizationId, variantIds);
        return PageResponse.of(
                result, m -> InventoryViews.movement(m, numbers.get(m.getBatchId()), labels.get(m.getVariantId())));
    }

    private Instant onlineLimit(long organizationId, Instant now) {
        return now.plus(Duration.ofMinutes(settings.settingsOf(organizationId).onlineSaleCutoffMinutes()));
    }

    private static StockSummaryResponse summary(
            VariantInfo variant, List<InventoryBatch> open, Instant now, Instant onlineLimit) {
        List<InventoryBatch> sellable = open.stream()
                .filter(b -> b.getStatus() == BatchStatus.ACTIVE && !b.isExpiredAt(now))
                .toList();
        int sellableQuantity =
                sellable.stream().mapToInt(InventoryBatch::getAvailable).sum();
        int onlineQuantity = sellable.stream()
                .filter(b -> b.getExpiresAt().isAfter(onlineLimit))
                .mapToInt(InventoryBatch::getAvailable)
                .sum();
        int reserved = open.stream().mapToInt(InventoryBatch::getReserved).sum();
        int expired = open.stream()
                .filter(b -> b.isExpiredAt(now))
                .mapToInt(b -> b.getAvailable() + b.getReserved())
                .sum();
        Instant nextExpiry = sellable.stream()
                .filter(b -> b.getAvailable() > 0)
                .map(InventoryBatch::getExpiresAt)
                .min(Comparator.naturalOrder())
                .orElse(null);
        return new StockSummaryResponse(
                variant.variantId(),
                variant.sku(),
                variant.productName(),
                variant.variantName(),
                sellableQuantity,
                onlineQuantity,
                reserved,
                expired,
                sellable.size(),
                nextExpiry);
    }
}
