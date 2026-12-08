package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import java.util.regex.Pattern;

/** A sellable item (OQ-09), for example {@code CAKE-BF-500} "500 g". The SKU is immutable; whole units only (OQ-19). */
@Entity
@Table(name = "product_variant")
public class ProductVariant extends BaseEntity implements OrganizationOwned {

    private static final Pattern SKU = Pattern.compile("^[A-Z0-9][A-Z0-9-]{1,39}$");

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "product_id", nullable = false, updatable = false)
    private Long productId;

    @Column(name = "sku", nullable = false, updatable = false, length = 40)
    private String sku;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected ProductVariant() {
        this.organizationId = 0L;
        this.productId = 0L;
        this.sku = "";
        this.name = "";
    }

    private ProductVariant(Long organizationId, Long productId, String sku, String name, int displayOrder) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.productId = Objects.requireNonNull(productId, "productId");
        if (!SKU.matcher(sku).matches()) {
            throw new IllegalArgumentException("sku must be 2-40 upper-case letters, digits or '-'");
        }
        this.sku = sku;
        update(name, displayOrder);
    }

    public static ProductVariant create(
            Long organizationId, Long productId, String sku, String name, int displayOrder) {
        return new ProductVariant(organizationId, productId, sku, name, displayOrder);
    }

    public final void update(String name, int displayOrder) {
        if (displayOrder < 0) {
            throw new IllegalArgumentException("displayOrder must be >= 0");
        }
        this.name = Texts.required(name, "name", 100);
        this.displayOrder = displayOrder;
    }

    public void deactivate() {
        this.active = false;
    }

    public void reactivate() {
        this.active = true;
    }

    @Override
    public Long getOrganizationId() {
        return organizationId;
    }

    public Long getProductId() {
        return productId;
    }

    public String getSku() {
        return sku;
    }

    public String getName() {
        return name;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public boolean isActive() {
        return active;
    }
}
