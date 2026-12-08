package com.bakeflow.catalog.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.api.dto.GstRateRequest;
import com.bakeflow.catalog.api.dto.HsnCodeCreateRequest;
import com.bakeflow.catalog.api.dto.HsnCodeResponse;
import com.bakeflow.catalog.api.dto.HsnCodeUpdateRequest;
import com.bakeflow.catalog.application.TaxService;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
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

/** HSN codes and GST rate history (catalog-api.md §4, ADR-006, ADR-056). */
@RestController
@RequestMapping(HsnCodeController.BASE)
@Tag(name = "Catalog – tax")
public class HsnCodeController {

    static final String BASE = "/api/v1/hsn-codes";

    private final TaxService tax;

    public HsnCodeController(TaxService tax) {
        this.tax = tax;
    }

    @GetMapping
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "List HSN codes with their rate history")
    public List<HsnCodeResponse> list(@AuthenticationPrincipal AuthenticatedStaff caller) {
        return tax.list(caller);
    }

    @PostMapping
    @RequiresPermission(CatalogPermissions.CATALOG_TAX_MANAGE)
    @Operation(summary = "Create an HSN code with its first GST rate")
    public ResponseEntity<HsnCodeResponse> create(
            @AuthenticationPrincipal AuthenticatedStaff caller, @Valid @RequestBody HsnCodeCreateRequest body) {
        HsnCodeResponse created = tax.create(caller, body);
        return ResponseEntity.created(URI.create(BASE + "/" + created.id())).body(created);
    }

    @GetMapping("/{hsnCodeId}")
    @RequiresPermission(CatalogPermissions.CATALOG_VIEW)
    @Operation(summary = "Get an HSN code with its rate history")
    public HsnCodeResponse get(@AuthenticationPrincipal AuthenticatedStaff caller, @PathVariable long hsnCodeId) {
        return tax.get(caller, hsnCodeId);
    }

    @PutMapping("/{hsnCodeId}")
    @RequiresPermission(CatalogPermissions.CATALOG_TAX_MANAGE)
    @Operation(summary = "Update the description (the code is immutable)")
    public HsnCodeResponse update(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long hsnCodeId,
            @Valid @RequestBody HsnCodeUpdateRequest body) {
        return tax.update(caller, hsnCodeId, body);
    }

    @PostMapping("/{hsnCodeId}/gst-rates")
    @RequiresPermission(CatalogPermissions.CATALOG_TAX_MANAGE)
    @Operation(summary = "Schedule a GST rate from an IST date (today or later)")
    public ResponseEntity<HsnCodeResponse> scheduleRate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long hsnCodeId,
            @Valid @RequestBody GstRateRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tax.scheduleRate(caller, hsnCodeId, body));
    }

    @DeleteMapping("/{hsnCodeId}/gst-rates/{rateId}")
    @RequiresPermission(CatalogPermissions.CATALOG_TAX_MANAGE)
    @Operation(summary = "Cancel the latest rate before it takes effect")
    public ResponseEntity<Void> cancelRate(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long hsnCodeId,
            @PathVariable long rateId) {
        tax.cancelRate(caller, hsnCodeId, rateId);
        return ResponseEntity.noContent().build();
    }
}
