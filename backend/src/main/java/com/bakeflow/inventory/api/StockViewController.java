package com.bakeflow.inventory.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.api.dto.BatchResponse;
import com.bakeflow.inventory.api.dto.MovementResponse;
import com.bakeflow.inventory.api.dto.StockSummaryResponse;
import com.bakeflow.inventory.application.StockViewService;
import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Branch stock views and movement history (inventory-api.md §4–5); branch scope per ADR-048. */
@RestController
@RequestMapping("/api/v1/branches/{branchId}/inventory")
@Tag(name = "Inventory – stock views")
public class StockViewController {

    private final StockViewService views;

    public StockViewController(StockViewService views) {
        this.views = views;
    }

    @GetMapping("/stock")
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
    @Operation(summary = "Stock per variant: sellable now, online, reserved, expired, next expiry")
    public List<StockSummaryResponse> stock(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long branchId) {
        return views.stock(caller, branchId);
    }

    @GetMapping("/variants/{variantId}/batches")
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
    @Operation(summary = "Batches of a variant in FEFO order (expiry, then id)")
    public List<BatchResponse> batches(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long variantId,
            @RequestParam(defaultValue = "false") boolean includeClosed) {
        return views.batches(caller, branchId, variantId, includeClosed);
    }

    @GetMapping("/expiring")
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
    @Operation(summary = "Batches with stock expiring within the given hours, including expired ones")
    public List<BatchResponse> expiring(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @RequestParam(defaultValue = "24") @Min(1) @Max(168) int withinHours) {
        return views.expiring(caller, branchId, withinHours);
    }

    @GetMapping("/movements")
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
    @Operation(summary = "Stock movement ledger of the branch, newest first")
    @SuppressWarnings("java:S107")
    public PageResponse<MovementResponse> movements(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @RequestParam(required = false) @Nullable Long variantId,
            @RequestParam(required = false) @Nullable Long batchId,
            @RequestParam(required = false) @Nullable MovementKind type,
            @RequestParam(required = false) @Nullable Instant from,
            @RequestParam(required = false) @Nullable Instant to,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return views.movements(caller, branchId, variantId, batchId, type, from, to, page, size);
    }
}
