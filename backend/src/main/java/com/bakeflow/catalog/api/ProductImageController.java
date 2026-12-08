package com.bakeflow.catalog.api;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.CatalogPermissions;
import com.bakeflow.catalog.api.dto.ImageResponse;
import com.bakeflow.catalog.application.ProductImageService;
import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.shared.error.InvalidRequestException;
import com.bakeflow.shared.security.RequiresPermission;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.io.IOException;
import java.net.URI;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** Upload and remove product images (catalog-api.md §8, ADR-059). The file name sent by the client is ignored. */
@RestController
@RequestMapping("/api/v1/products/{productId}/images")
@Tag(name = "Catalog – images")
public class ProductImageController {

    private final ProductImageService imageService;

    public ProductImageController(ProductImageService imageService) {
        this.imageService = imageService;
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Upload a JPEG or PNG (max 2 MB, 4000 × 4000 px, 5 per product)")
    public ResponseEntity<ImageResponse> upload(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long productId,
            @RequestParam("file") MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new InvalidRequestException(CatalogErrorCode.IMAGE_INVALID, "The upload could not be read.");
        }
        ImageResponse created = imageService.upload(caller, productId, file.getSize(), bytes);
        return ResponseEntity.created(URI.create(created.url())).body(created);
    }

    @DeleteMapping("/{imageId}")
    @RequiresPermission(CatalogPermissions.CATALOG_MANAGE)
    @Operation(summary = "Remove an image")
    public ResponseEntity<Void> remove(
            @AuthenticationPrincipal AuthenticatedStaff caller,
            @PathVariable long productId,
            @PathVariable long imageId) {
        imageService.remove(caller, productId, imageId);
        return ResponseEntity.noContent().build();
    }
}
