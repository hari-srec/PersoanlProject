package com.bakeflow.catalog.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.api.dto.ImageResponse;
import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.catalog.domain.ProductImage;
import com.bakeflow.catalog.infrastructure.images.ImageInspector;
import com.bakeflow.catalog.infrastructure.persistence.ProductImageRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.InvalidRequestException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.SharedErrorCode;
import com.bakeflow.shared.storage.FileStorage;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/**
 * Product images (ADR-059): validated and re-encoded by {@link ImageInspector}, stored under a random key. Files and
 * rows stay consistent: a stored file is deleted again if the transaction rolls back; a removed image's file is
 * deleted only after the transaction commits.
 */
@Service
public class ProductImageService {

    public static final int MAX_IMAGES_PER_PRODUCT = 5;
    private static final Pattern PUBLIC_KEY = Pattern.compile(FileStorage.KEY_PATTERN);
    private static final String PRODUCT_IMAGE = "PRODUCT_IMAGE";

    private final ProductRepository products;
    private final ProductImageRepository images;
    private final ImageInspector inspector;
    private final FileStorage storage;
    private final CatalogScope scope;
    private final AuditRecorder audit;

    public ProductImageService(
            ProductRepository products,
            ProductImageRepository images,
            ImageInspector inspector,
            FileStorage storage,
            CatalogScope scope,
            AuditRecorder audit) {
        this.products = products;
        this.images = images;
        this.inspector = inspector;
        this.storage = storage;
        this.scope = scope;
        this.audit = audit;
    }

    /** A file served by the public read endpoint. */
    public record ImageFile(byte[] content, String contentType) {}

    @Transactional
    public ImageResponse upload(AuthenticatedStaff caller, long productId, long declaredSize, byte[] upload) {
        long organizationId = scope.organizationOf(caller);
        if (products.findByIdAndOrganizationId(productId, organizationId).isEmpty()) {
            throw new ResourceNotFoundException("Product", productId);
        }
        if (declaredSize > ImageInspector.MAX_BYTES) {
            throw new InvalidRequestException(SharedErrorCode.PAYLOAD_TOO_LARGE, "Images may be at most 2 MB.");
        }
        long existing = images.countByOrganizationIdAndProductId(organizationId, productId);
        if (existing >= MAX_IMAGES_PER_PRODUCT) {
            throw new BusinessRuleException(
                    CatalogErrorCode.IMAGE_LIMIT, "A product can have at most " + MAX_IMAGES_PER_PRODUCT + " images.");
        }
        ImageInspector.CleanImage clean = inspector.inspect(upload);
        String key = UUID.randomUUID().toString().replace("-", "") + "." + clean.extension();
        storage.store(key, clean.content());
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status != STATUS_COMMITTED) {
                    storage.delete(key);
                }
            }
        });
        ProductImage image = images.save(new ProductImage(
                organizationId,
                productId,
                key,
                clean.contentType(),
                clean.content().length,
                clean.width(),
                clean.height(),
                (int) existing));
        audit.record(AuditEntryRequest.of("PRODUCT_IMAGE_ADDED", PRODUCT_IMAGE, image.getId())
                .withScope(organizationId, null)
                .withChange(
                        null,
                        Map.of(
                                "productId",
                                productId,
                                "storageKey",
                                key,
                                "contentType",
                                clean.contentType(),
                                "width",
                                clean.width(),
                                "height",
                                clean.height(),
                                "sizeBytes",
                                clean.content().length))
                .withSummary("Image added to product " + productId));
        return CatalogViews.image(image);
    }

    @Transactional
    public void remove(AuthenticatedStaff caller, long productId, long imageId) {
        long organizationId = scope.organizationOf(caller);
        ProductImage image = images.findByIdAndOrganizationIdAndProductId(imageId, organizationId, productId)
                .orElseThrow(() -> new ResourceNotFoundException("Image", imageId));
        images.delete(image);
        String key = image.getStorageKey();
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                storage.delete(key);
            }
        });
        audit.record(AuditEntryRequest.of("PRODUCT_IMAGE_REMOVED", PRODUCT_IMAGE, imageId)
                .withScope(organizationId, null)
                .withChange(Map.of("productId", productId, "storageKey", key), null)
                .withSummary("Image removed from product " + productId));
    }

    /** Public read by unguessable key (ADR-059); anything that is not a well-formed key is simply not found. */
    @Transactional(readOnly = true)
    public Optional<ImageFile> read(String key) {
        if (!PUBLIC_KEY.matcher(key).matches()) {
            return Optional.empty();
        }
        return images.findByStorageKey(key)
                .flatMap(image -> storage.read(key).map(bytes -> new ImageFile(bytes, image.getContentType())));
    }
}
