package com.bakeflow.inventory.application;

import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.MovementResponse;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.inventory.domain.StockMovement;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import org.springframework.stereotype.Component;

/** Builds inventory responses with the variant labels from the catalog (one look-up per response). */
@Component
class InventoryViews {

    private final CatalogApi catalog;

    InventoryViews(CatalogApi catalog) {
        this.catalog = catalog;
    }

    Map<Long, VariantInfo> labels(long organizationId, Collection<Long> variantIds) {
        return catalog.variantInfos(organizationId, variantIds);
    }

    static BatchResponse batch(InventoryBatch b, VariantInfo variant, Instant now, Instant onlineLimit) {
        return new BatchResponse(
                b.getId(),
                b.getBatchNumber(),
                b.getVariantId(),
                variant.sku(),
                variant.productName(),
                variant.variantName(),
                b.getSource().name(),
                b.getSupplierLot(),
                b.getManufacturedAt(),
                b.getExpiresAt(),
                new BatchResponse.Quantities(
                        b.getReceived(),
                        b.getAvailable(),
                        b.getReserved(),
                        b.getSold(),
                        b.getWasted(),
                        b.getAdjusted(),
                        b.getTransferredOut()),
                b.getStatus().name(),
                b.isExpiredAt(now),
                b.getExpiresAt().isAfter(onlineLimit),
                b.getVersion(),
                b.getCreatedAt());
    }

    static MovementResponse movement(StockMovement m, String batchNumber, VariantInfo variant) {
        return new MovementResponse(
                m.getId(),
                m.getCreatedAt(),
                m.getType().name(),
                m.getBatchId(),
                batchNumber,
                m.getVariantId(),
                variant.sku(),
                variant.productName(),
                variant.variantName(),
                m.getQuantity(),
                m.getAvailableDelta(),
                m.getReservedDelta(),
                m.getAvailableAfter(),
                m.getReservedAfter(),
                m.getReferenceType(),
                m.getReferenceId(),
                m.getCreatedBy(),
                m.getActorRole());
    }
}
