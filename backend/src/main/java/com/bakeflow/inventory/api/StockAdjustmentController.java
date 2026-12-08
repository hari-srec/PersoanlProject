package com.bakeflow.inventory.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.api.dto.AdjustmentDecisionRequest;
import com.bakeflow.inventory.api.dto.AdjustmentRejectRequest;
import com.bakeflow.inventory.api.dto.AdjustmentRequest;
import com.bakeflow.inventory.api.dto.AdjustmentResponse;
import com.bakeflow.inventory.application.StockAdjustmentService;
import com.bakeflow.inventory.domain.AdjustmentStatus;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import com.bakeflow.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.jspecify.annotations.Nullable;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Stock adjustments (inventory-api.md §9, ADR-066); branch scope per ADR-048, checked before the body. */
@RestController
@RequestMapping("/api/v1/branches/{branchId}/inventory/adjustments")
@Tag(name = "Inventory – stock adjustments")
public class StockAdjustmentController {

    private final StockAdjustmentService adjustments;

    public StockAdjustmentController(StockAdjustmentService adjustments) {
        this.adjustments = adjustments;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_ADJUSTMENT_RECORD)
    @Operation(summary = "Request an adjustment: applied at once within the thresholds, otherwise pending approval")
    public AdjustmentResponse request(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @Valid @RequestBody AdjustmentRequest body) {
        return adjustments.request(caller, branchId, body);
    }

    @GetMapping
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_ADJUSTMENT_RECORD)
    @Operation(summary = "Adjustments of the branch (approvers) or own (others), newest first")
    public PageResponse<AdjustmentResponse> list(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @RequestParam(required = false) @Nullable AdjustmentStatus status,
            @RequestParam(defaultValue = "0") @Min(0) @Max(100_000) int page,
            @RequestParam(defaultValue = "50") @Min(1) @Max(200) int size) {
        return adjustments.list(caller, branchId, status, page, size);
    }

    @PostMapping("/{adjustmentId}/approve")
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_ADJUSTMENT_APPROVE)
    @Operation(summary = "Approve someone else's pending adjustment (stock re-checked)")
    public AdjustmentResponse approve(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long adjustmentId,
            @Valid @RequestBody AdjustmentDecisionRequest body) {
        return adjustments.approve(caller, branchId, adjustmentId, body);
    }

    @PostMapping("/{adjustmentId}/reject")
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_ADJUSTMENT_APPROVE)
    @Operation(summary = "Reject someone else's pending adjustment with a reason")
    public AdjustmentResponse reject(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long adjustmentId,
            @Valid @RequestBody AdjustmentRejectRequest body) {
        return adjustments.reject(caller, branchId, adjustmentId, body);
    }

    @PostMapping("/{adjustmentId}/cancel")
    @RequiresBranchWritePermission(InventoryPermissions.INVENTORY_ADJUSTMENT_RECORD)
    @Operation(summary = "Cancel own pending adjustment")
    public AdjustmentResponse cancel(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long adjustmentId,
            @Valid @RequestBody AdjustmentDecisionRequest body) {
        return adjustments.cancel(caller, branchId, adjustmentId, body);
    }
}
