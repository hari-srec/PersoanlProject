package com.bakeflow.inventory.application;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.api.dto.AdjustmentResponse;
import com.bakeflow.inventory.api.dto.AlertSummaryResponse;
import com.bakeflow.inventory.api.dto.AlertsResponse;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.LowStockAlert;
import com.bakeflow.inventory.domain.BatchStatus;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.infrastructure.persistence.InventoryBatchRepository;
import com.bakeflow.organization.OrganizationSettings;
import com.bakeflow.organization.OrganizationSettingsApi;
import com.bakeflow.shared.security.CurrentPermissions;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Inventory alerts computed on read (FR-BR-12, FR-BR-14, ADR-068): near expiry, expired not written off, low stock,
 * blocked batches, pending adjustments. Expiry is derived from {@code expires_at} (ADR-013). No costs.
 */
@Service
public class AlertService {

    private final InventoryBatchRepository batches;
    private final InventoryScope scope;
    private final InventoryViews views;
    private final CatalogApi catalog;
    private final OrganizationSettingsApi settings;
    private final StockAdjustmentService adjustments;
    private final CurrentPermissions permissions;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public AlertService(
            InventoryBatchRepository batches,
            InventoryScope scope,
            InventoryViews views,
            CatalogApi catalog,
            OrganizationSettingsApi settings,
            StockAdjustmentService adjustments,
            CurrentPermissions permissions,
            Clock clock) {
        this.batches = batches;
        this.scope = scope;
        this.views = views;
        this.catalog = catalog;
        this.settings = settings;
        this.adjustments = adjustments;
        this.permissions = permissions;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public AlertsResponse alerts(AuthenticatedStaff caller, long branchId) {
        long organizationId = scope.organizationOf(caller);
        Instant now = clock.instant();
        OrganizationSettings org = settings.settingsOf(organizationId);
        Instant onlineLimit = now.plus(Duration.ofMinutes(org.onlineSaleCutoffMinutes()));
        Lists lists = lists(organizationId, branchId, now, org);
        Set<Long> variantIds = new HashSet<>(lists.lowStock.keySet());
        lists.batches().forEach(b -> variantIds.add(b.getVariantId()));
        Map<Long, VariantInfo> labels = views.labels(organizationId, variantIds);
        List<LowStockAlert> lowStock = lists.lowStock.entrySet().stream()
                .map(e -> {
                    VariantInfo v = labels.get(e.getKey());
                    return new LowStockAlert(
                            v.variantId(), v.sku(), v.productName(), v.variantName(), e.getValue()[0], e.getValue()[1]);
                })
                .sorted(Comparator.comparing(LowStockAlert::productName, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(LowStockAlert::variantName, String.CASE_INSENSITIVE_ORDER))
                .toList();
        return new AlertsResponse(
                toViews(lists.nearExpiry, labels, now, onlineLimit),
                toViews(lists.expired, labels, now, onlineLimit),
                lowStock,
                toViews(lists.blocked, labels, now, onlineLimit),
                pendingOf(caller, branchId),
                org.nearExpiryHours());
    }

    @Transactional(readOnly = true)
    public AlertSummaryResponse summary(AuthenticatedStaff caller, long branchId) {
        long organizationId = scope.organizationOf(caller);
        Lists lists = lists(organizationId, branchId, clock.instant(), settings.settingsOf(organizationId));
        int pending = pendingOf(caller, branchId).size();
        int total =
                lists.nearExpiry.size() + lists.expired.size() + lists.lowStock.size() + lists.blocked.size() + pending;
        return new AlertSummaryResponse(
                lists.nearExpiry.size(),
                lists.expired.size(),
                lists.lowStock.size(),
                lists.blocked.size(),
                pending,
                total);
    }

    private List<AdjustmentResponse> pendingOf(AuthenticatedStaff caller, long branchId) {
        return permissions.has(InventoryPermissions.INVENTORY_ADJUSTMENT_RECORD)
                ? adjustments.pending(caller, branchId)
                : List.of();
    }

    private Lists lists(long organizationId, long branchId, Instant now, OrganizationSettings org) {
        Instant nearLimit = now.plus(Duration.ofHours(org.nearExpiryHours()));
        List<InventoryBatch> soon = batches.findExpiringBy(organizationId, branchId, nearLimit);
        List<InventoryBatch> expired =
                soon.stream().filter(b -> b.isExpiredAt(now)).toList();
        List<InventoryBatch> nearExpiry = soon.stream()
                .filter(b -> !b.isExpiredAt(now) && b.getStatus() == BatchStatus.ACTIVE)
                .toList();
        List<InventoryBatch> blocked = batches.findBlocked(organizationId, branchId).stream()
                .filter(b -> b.getAvailable() + b.getReserved() > 0)
                .toList();
        Map<Long, Integer> sellable = batches.findOpenByBranch(organizationId, branchId).stream()
                .filter(b -> b.getStatus() == BatchStatus.ACTIVE && !b.isExpiredAt(now))
                .collect(Collectors.groupingBy(
                        InventoryBatch::getVariantId, Collectors.summingInt(InventoryBatch::getAvailable)));
        Map<Long, int[]> lowStock = new java.util.LinkedHashMap<>();
        catalog.lowStockThresholds(organizationId, branchId).forEach((variantId, threshold) -> {
            int quantity = sellable.getOrDefault(variantId, 0);
            if (quantity < threshold) {
                lowStock.put(variantId, new int[] {quantity, threshold});
            }
        });
        return new Lists(nearExpiry, expired, blocked, lowStock);
    }

    private static List<BatchResponse> toViews(
            List<InventoryBatch> list, Map<Long, VariantInfo> labels, Instant now, Instant onlineLimit) {
        List<BatchResponse> result = new ArrayList<>();
        list.forEach(b -> result.add(InventoryViews.batch(b, labels.get(b.getVariantId()), now, onlineLimit)));
        return result;
    }

    private record Lists(
            List<InventoryBatch> nearExpiry,
            List<InventoryBatch> expired,
            List<InventoryBatch> blocked,
            Map<Long, int[]> lowStock) {

        List<InventoryBatch> batches() {
            List<InventoryBatch> all = new ArrayList<>(nearExpiry);
            all.addAll(expired);
            all.addAll(blocked);
            return all;
        }
    }
}
