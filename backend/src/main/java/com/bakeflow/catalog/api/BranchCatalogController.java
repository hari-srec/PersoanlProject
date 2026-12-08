package com.bakeflow.catalog.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.api.dto.AvailabilityRequest;
import com.bakeflow.catalog.api.dto.BranchCatalogItemResponse;
import com.bakeflow.catalog.application.BranchCatalogService;
import com.bakeflow.shared.security.RequiresBranchPermission;
import com.bakeflow.shared.security.RequiresBranchWritePermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** A branch's catalog and availability (catalog-api.md §7); branch scope per ADR-048 (checked before the body). */
@RestController
@RequestMapping("/api/v1/branches/{branchId}/catalog")
@Tag(name = "Catalog – branch availability")
public class BranchCatalogController {

    private final BranchCatalogService branchCatalog;

    public BranchCatalogController(BranchCatalogService branchCatalog) {
        this.branchCatalog = branchCatalog;
    }

    @GetMapping
    @RequiresBranchPermission(CatalogPermissions.CATALOG_AVAILABILITY_VIEW)
    @Operation(summary = "Active variants with price, sellability and availability at this branch")
    public List<BranchCatalogItemResponse> list(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @RequestParam(defaultValue = "false") boolean availableOnly) {
        return branchCatalog.list(caller, branchId, availableOnly);
    }

    @PutMapping("/variants/{variantId}")
    @RequiresBranchWritePermission(CatalogPermissions.CATALOG_AVAILABILITY_MANAGE)
    @Operation(summary = "Set POS/online availability and the low-stock threshold")
    public BranchCatalogItemResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long branchId,
            @PathVariable long variantId,
            @Valid @RequestBody AvailabilityRequest body) {
        return branchCatalog.update(caller, branchId, variantId, body);
    }
}
