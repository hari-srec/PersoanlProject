package com.bakeflow.catalog.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.api.dto.ProductRequest;
import com.bakeflow.catalog.api.dto.ProductResponse;
import com.bakeflow.catalog.api.dto.ProductSummaryResponse;
import com.bakeflow.catalog.api.dto.VariantCreateRequest;
import com.bakeflow.catalog.api.dto.VariantResponse;
import com.bakeflow.catalog.api.dto.VersionRequest;
import com.bakeflow.catalog.application.ProductService;
import com.bakeflow.shared.security.RequiresPermission;
import com.bakeflow.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** Products of the caller's organization (catalog-api.md §5). No response contains costs (ADR-057). */
@RestController
@RequestMapping(ProductController.BASE)
@Tag(name = "Catalog – products")
public class ProductController {

    static final String BASE = "/api/v1/products";

    private final ProductService products;

    public ProductController(ProductService products) {
        this.products = products;
    }

    @GetMapping
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "List products (?categoryId&active&q, paged)")
    public PageResponse<ProductSummaryResponse> list(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @RequestParam(required = false) @Nullable Long categoryId,
            @RequestParam(required = false) @Nullable Boolean active,
            @RequestParam(required = false) @Nullable String q,
            @PageableDefault(size = 20, sort = "name", direction = Sort.Direction.ASC) Pageable pageable) {
        return products.list(caller, categoryId, active, q, pageable);
    }

    @PostMapping
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Create a product with at least one variant")
    public ResponseEntity<ProductResponse> create(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody ProductRequest body) {
        ProductResponse created = products.create(caller, body);
        return ResponseEntity.created(URI.create(BASE + "/" + created.id())).body(created);
    }

    @GetMapping("/{productId}")
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "Get a product with variants, current prices and images")
    public ProductResponse get(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long productId) {
        return products.get(caller, productId);
    }

    @PutMapping("/{productId}")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Update a product (variants have their own endpoints)")
    public ProductResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long productId,
            @Valid @RequestBody ProductRequest body) {
        return products.update(caller, productId, body);
    }

    @PostMapping("/{productId}/deactivate")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Deactivate a product")
    public ProductResponse deactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long productId,
            @Valid @RequestBody VersionRequest body) {
        return products.setActive(caller, productId, false, body.version());
    }

    @PostMapping("/{productId}/reactivate")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Reactivate a product")
    public ProductResponse reactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long productId,
            @Valid @RequestBody VersionRequest body) {
        return products.setActive(caller, productId, true, body.version());
    }

    @PostMapping("/{productId}/variants")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Add a variant")
    public ResponseEntity<VariantResponse> addVariant(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long productId,
            @Valid @RequestBody VariantCreateRequest body) {
        VariantResponse created = products.addVariant(caller, productId, body);
        return ResponseEntity.created(URI.create(VariantController.BASE + "/" + created.id()))
                .body(created);
    }
}
