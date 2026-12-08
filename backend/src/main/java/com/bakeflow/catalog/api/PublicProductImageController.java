package com.bakeflow.catalog.api;

import com.bakeflow.catalog.application.ProductImageService;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.security.PublicEndpoint;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Duration;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

/**
 * Public read of product images by random key (ADR-059): product photos are not secret, appear on the storefront
 * (3.9) and {@code <img>} tags cannot send bearer tokens. Served with the stored type, {@code nosniff}, inline and
 * long immutable caching (a key never changes content).
 */
@RestController
@Tag(name = "Catalog – images")
public class PublicProductImageController {

    private final ProductImageService imageService;

    public PublicProductImageController(ProductImageService imageService) {
        this.imageService = imageService;
    }

    @GetMapping("/api/v1/product-images/{imageKey}")
    @PublicEndpoint
    @Operation(summary = "Product image by key (public)")
    public ResponseEntity<byte[]> image(@PathVariable String imageKey) {
        ProductImageService.ImageFile file =
                imageService.read(imageKey).orElseThrow(() -> new ResourceNotFoundException("Image", "with this key"));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header("X-Content-Type-Options", "nosniff")
                .header(
                        HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().build().toString())
                .cacheControl(
                        CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(file.content());
    }
}
