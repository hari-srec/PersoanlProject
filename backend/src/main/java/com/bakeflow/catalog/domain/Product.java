package com.bakeflow.catalog.domain;

import com.bakeflow.catalog.FoodType;
import com.bakeflow.catalog.StorageType;
import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * A product of the organization (FR-ADM-04, ADR-055): category, HSN code (shared by all variants), food and storage
 * type, default shelf life (suggests batch expiry in 3.4) and allergens. Sold through its {@link ProductVariant}s.
 */
@Entity
@Table(name = "product")
public class Product extends BaseEntity implements OrganizationOwned {

    public static final int MAX_SHELF_LIFE_HOURS = 8760;

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "category_id", nullable = false)
    private Long categoryId;

    @Column(name = "hsn_code_id", nullable = false)
    private Long hsnCodeId;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    @Column(name = "description", length = 2000)
    private @Nullable String description;

    @Enumerated(EnumType.STRING)
    @Column(name = "food_type", nullable = false, length = 10)
    private FoodType foodType;

    @Enumerated(EnumType.STRING)
    @Column(name = "storage_type", nullable = false, length = 10)
    private StorageType storageType;

    @Column(name = "default_shelf_life_hours", nullable = false)
    private int defaultShelfLifeHours;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "product_allergen", joinColumns = @JoinColumn(name = "product_id"))
    @Enumerated(EnumType.STRING)
    @Column(name = "allergen", nullable = false, length = 20)
    private Set<Allergen> allergens = new HashSet<>();

    protected Product() {
        this.organizationId = 0L;
        this.categoryId = 0L;
        this.hsnCodeId = 0L;
        this.name = "";
        this.foodType = FoodType.VEG;
        this.storageType = StorageType.AMBIENT;
    }

    private Product(Long organizationId) {
        this();
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
    }

    /** Details of a product as entered by the admin. */
    public record Details(
            Long categoryId,
            Long hsnCodeId,
            String name,
            @Nullable String description,
            FoodType foodType,
            StorageType storageType,
            int defaultShelfLifeHours,
            Collection<Allergen> allergens) {}

    public static Product create(Long organizationId, Details details) {
        Product product = new Product(organizationId);
        product.update(details);
        return product;
    }

    public final void update(Details details) {
        if (details.defaultShelfLifeHours() < 1 || details.defaultShelfLifeHours() > MAX_SHELF_LIFE_HOURS) {
            throw new IllegalArgumentException("defaultShelfLifeHours must be 1-" + MAX_SHELF_LIFE_HOURS);
        }
        this.categoryId = Objects.requireNonNull(details.categoryId(), "categoryId");
        this.hsnCodeId = Objects.requireNonNull(details.hsnCodeId(), "hsnCodeId");
        this.name = Texts.required(details.name(), "name", 150);
        this.description = Texts.optional(details.description(), "description", 2000);
        this.foodType = Objects.requireNonNull(details.foodType(), "foodType");
        this.storageType = Objects.requireNonNull(details.storageType(), "storageType");
        this.defaultShelfLifeHours = details.defaultShelfLifeHours();
        this.allergens.clear();
        this.allergens.addAll(details.allergens());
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

    public Long getCategoryId() {
        return categoryId;
    }

    public Long getHsnCodeId() {
        return hsnCodeId;
    }

    public String getName() {
        return name;
    }

    public @Nullable String getDescription() {
        return description;
    }

    public FoodType getFoodType() {
        return foodType;
    }

    public StorageType getStorageType() {
        return storageType;
    }

    public int getDefaultShelfLifeHours() {
        return defaultShelfLifeHours;
    }

    public boolean isActive() {
        return active;
    }

    /** Sorted in declaration order. */
    public Set<Allergen> getAllergens() {
        return allergens.isEmpty() ? EnumSet.noneOf(Allergen.class) : EnumSet.copyOf(allergens);
    }
}
