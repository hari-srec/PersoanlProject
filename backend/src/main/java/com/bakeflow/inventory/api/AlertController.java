package com.bakeflow.inventory.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.inventory.InventoryPermissions;
import com.bakeflow.inventory.api.dto.AlertSummaryResponse;
import com.bakeflow.inventory.api.dto.AlertsResponse;
import com.bakeflow.inventory.application.AlertService;
import com.bakeflow.shared.security.RequiresBranchPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Inventory alerts of a branch (inventory-api.md §12, ADR-068); branch scope per ADR-048. */
@RestController
@RequestMapping("/api/v1/branches/{branchId}/inventory/alerts")
@Tag(name = "Inventory – alerts")
public class AlertController {

    private final AlertService alerts;

    public AlertController(AlertService alerts) {
        this.alerts = alerts;
    }

    @GetMapping
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
    @Operation(summary = "Near expiry, expired not written off, low stock, blocked, pending adjustments")
    public AlertsResponse alerts(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long branchId) {
        return alerts.alerts(caller, branchId);
    }

    @GetMapping("/summary")
    @RequiresBranchPermission(InventoryPermissions.INVENTORY_BATCH_VIEW)
    @Operation(summary = "Alert counts for the header badge")
    public AlertSummaryResponse summary(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long branchId) {
        return alerts.summary(caller, branchId);
    }
}
