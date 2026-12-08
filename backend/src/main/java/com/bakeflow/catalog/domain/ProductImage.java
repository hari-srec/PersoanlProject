package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EntityListeners;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.Objects;
import java.util.regex.Pattern;
import org.hibernate.Hibernate;
import org.jspecify.annotations.Nullable;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

/** Metadata of a product image; the bytes live in {@code FileStorage} under {@link #getStorageKey()} (ADR-059). */
@Entity
@Table(name = "product_image")
@EntityListeners(AuditingEntityListener.class)
public class ProductImage implements OrganizationOwned {

    public static final Pattern STORAGE_KEY = Pattern.compile("^[0-9a-f]{32}\\.(jpg|png)$");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "storage_key", nullable = false, updatable = false, length = 64)
    private String storageKey;

    @Column(name = "content_type", nullable = false, updatable = false, length = 20)
    private String contentType;

    @Column(name = "size_bytes", nullable = false, updatable = false)
    private int sizeBytes;

    @Column(name = "width", nullable = false, updatable = false)
    private int width;

    @Column(name = "height", nullable = false, updatable = false)
    private int height;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private @Nullable Instant createdAt;

    @CreatedBy
    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private @Nullable String createdBy;

    protected ProductImage() {
        this.organizationId = 0L;
        this.productId = 0L;
        this.storageKey = "";
        this.contentType = "";
    }

    @SuppressWarnings("java:S107")
    public ProductImage(
            Long organizationId,
            Long productId,
            String storageKey,
            String contentType,
            int sizeBytes,
            int width,
            int height,
            int displayOrder) {
        if (!STORAGE_KEY.matcher(storageKey).matches()) {
            throw new IllegalArgumentException("invalid storage key");
        }
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.productId = Objects.requireNonNull(productId, "productId");
        this.storageKey = storageKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.width = width;
        this.height = height;
        this.displayOrder = displayOrder;
    }

    public @Nullable Long getId() {
        return id;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getProductId() {
        return productId;
    }

    public String getStorageKey() {
        return storageKey;
    }

    public String getContentType() {
        return contentType;
    }

    public int getSizeBytes() {
        return sizeBytes;
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public @Nullable Instant getCreatedAt() {
        return createdAt;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        if (this == other) {
            return true;
        }
        if (other == null || Hibernate.getClass(this) != Hibernate.getClass(other)) {
            return false;
        }
        return id != null && id.equals(((ProductImage) other).id);
    }

    @Override
    public int hashCode() {
        return Hibernate.getClass(this).hashCode();
    }
}
