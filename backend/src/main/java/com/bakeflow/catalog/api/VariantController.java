package com.bakeflow.catalog.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.api.dto.CostRequest;
import com.bakeflow.catalog.api.dto.CostResponse;
import com.bakeflow.catalog.api.dto.PriceRequest;
import com.bakeflow.catalog.api.dto.PriceResponse;
import com.bakeflow.catalog.api.dto.VariantResponse;
import com.bakeflow.catalog.api.dto.VariantUpdateRequest;
import com.bakeflow.catalog.api.dto.VersionRequest;
import com.bakeflow.catalog.application.PricingService;
import com.bakeflow.catalog.application.ProductService;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Variants, their price history and their standard costs (catalog-api.md §5–6). Costs are only served by the
 * {@code /costs} endpoints, which need the cost permissions (ADR-057).
 */
@RestController
@RequestMapping(VariantController.BASE)
@Tag(name = "Catalog – variants, prices, costs")
public class VariantController {

    static final String BASE = "/api/v1/variants";

    private final ProductService products;
    private final PricingService pricing;

    public VariantController(ProductService products, PricingService pricing) {
        this.products = products;
        this.pricing = pricing;
    }

    @GetMapping("/{variantId}")
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "Get a variant with its current and next price")
    public VariantResponse get(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long variantId) {
        return products.getVariant(caller, variantId);
    }

    @PutMapping("/{variantId}")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Update name and order (the SKU is immutable)")
    public VariantResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @Valid @RequestBody VariantUpdateRequest body) {
        return products.updateVariant(caller, variantId, body);
    }

    @PostMapping("/{variantId}/deactivate")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Deactivate a variant")
    public VariantResponse deactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @Valid @RequestBody VersionRequest body) {
        return products.setVariantActive(caller, variantId, false, body.version());
    }

    @PostMapping("/{variantId}/reactivate")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Reactivate a variant")
    public VariantResponse reactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @Valid @RequestBody VersionRequest body) {
        return products.setVariantActive(caller, variantId, true, body.version());
    }

    @GetMapping("/{variantId}/prices")
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "Price history, newest first")
    public List<PriceResponse> prices(
            @AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long variantId) {
        return pricing.prices(caller, variantId);
    }

    @PostMapping("/{variantId}/prices")
    @RequiresPermission(CatalogPermissions.CATALOG_PRICE_MANAGE)
    @Operation(summary = "Set a price now or schedule one (no back-dating)")
    public ResponseEntity<PriceResponse> schedulePrice(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @Valid @RequestBody PriceRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricing.schedulePrice(caller, variantId, body));
    }

    @DeleteMapping("/{variantId}/prices/{priceId}")
    @RequiresPermission(CatalogPermissions.CATALOG_PRICE_MANAGE)
    @Operation(summary = "Cancel the latest price before it takes effect")
    public ResponseEntity<Void> cancelPrice(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @PathVariable long priceId) {
        pricing.cancelPrice(caller, variantId, priceId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{variantId}/costs")
    @RequiresPermission(CatalogPermissions.CATALOG_COST_VIEW)
    @Operation(summary = "Standard cost history (confidential)")
    public List<CostResponse> costs(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long variantId) {
        return pricing.costs(caller, variantId);
    }

    @PostMapping("/{variantId}/costs")
    @RequiresPermission(CatalogPermissions.CATALOG_COST_MANAGE)
    @Operation(summary = "Set or schedule a standard cost (no back-dating)")
    public ResponseEntity<CostResponse> scheduleCost(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @Valid @RequestBody CostRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(pricing.scheduleCost(caller, variantId, body));
    }

    @DeleteMapping("/{variantId}/costs/{costId}")
    @RequiresPermission(CatalogPermissions.CATALOG_COST_MANAGE)
    @Operation(summary = "Cancel the latest standard cost before it takes effect")
    public ResponseEntity<Void> cancelCost(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long variantId,
            @PathVariable long costId) {
        pricing.cancelCost(caller, variantId, costId);
        return ResponseEntity.noContent().build();
    }
}
