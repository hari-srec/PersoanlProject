package com.bakeflow.catalog.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.api.dto.CategoryOrderRequest;
import com.bakeflow.catalog.api.dto.CategoryRequest;
import com.bakeflow.catalog.api.dto.CategoryResponse;
import com.bakeflow.catalog.api.dto.VersionRequest;
import com.bakeflow.catalog.application.CategoryService;
import com.bakeflow.shared.error.ValidationException;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import org.jspecify.annotations.Nullable;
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

/** Product categories of the caller's organization (catalog-api.md §3). */
@RestController
@RequestMapping(CategoryController.BASE)
@Tag(name = "Catalog – categories")
public class CategoryController {

    static final String BASE = "/api/v1/categories";

    private final CategoryService categories;

    public CategoryController(CategoryService categories) {
        this.categories = categories;
    }

    @GetMapping
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "List categories (?active=true|false|all, default all)")
    public List<CategoryResponse> list(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @RequestParam(required = false) @Nullable String active) {
        return categories.list(caller, parseActive(active));
    }

    @PostMapping
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Create a category (added at the end of the order)")
    public ResponseEntity<CategoryResponse> create(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody CategoryRequest body) {
        CategoryResponse created = categories.create(caller, body);
        return ResponseEntity.created(URI.create(BASE + "/" + created.id())).body(created);
    }

    @PutMapping("/order")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Reorder all categories")
    public List<CategoryResponse> reorder(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody CategoryOrderRequest body) {
        return categories.reorder(caller, body.categoryIds());
    }

    @GetMapping("/{categoryId}")
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "Get a category")
    public CategoryResponse get(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long categoryId) {
        return categories.get(caller, categoryId);
    }

    @PutMapping("/{categoryId}")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Update a category")
    public CategoryResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long categoryId,
            @Valid @RequestBody CategoryRequest body) {
        return categories.update(caller, categoryId, body);
    }

    @PostMapping("/{categoryId}/deactivate")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Deactivate a category")
    public CategoryResponse deactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long categoryId,
            @Valid @RequestBody VersionRequest body) {
        return categories.setActive(caller, categoryId, false, body.version());
    }

    @PostMapping("/{categoryId}/reactivate")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Reactivate a category")
    public CategoryResponse reactivate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long categoryId,
            @Valid @RequestBody VersionRequest body) {
        return categories.setActive(caller, categoryId, true, body.version());
    }

    static @Nullable Boolean parseActive(@Nullable String active) {
        if (active == null || "all".equals(active)) {
            return null;
        }
        if ("true".equals(active) || "false".equals(active)) {
            return Boolean.valueOf(active);
        }
        throw ValidationException.of("active", "must be true, false or all");
    }
}
