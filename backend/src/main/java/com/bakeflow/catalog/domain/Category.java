package com.bakeflow.catalog.domain;

import com.bakeflow.shared.domain.BaseEntity;
import com.bakeflow.shared.domain.OrganizationOwned;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** A product category of the organization (FR-ADM-05, OQ-08). */
@Entity
@Table(name = "category")
public class Category extends BaseEntity implements OrganizationOwned {

    @Column(name = "organization_id", nullable = false, updatable = false)
    private Long organizationId;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private @Nullable String description;

    @Column(name = "display_order", nullable = false)
    private int displayOrder;

    @Column(name = "is_active", nullable = false)
    private boolean active = true;

    protected Category() {
        this.organizationId = 0L;
        this.name = "";
    }

    private Category(Long organizationId, String name, @Nullable String description, int displayOrder) {
        this.organizationId = Objects.requireNonNull(organizationId, "organizationId");
        this.name = Texts.required(name, "name", 100);
        this.description = Texts.optional(description, "description", 500);
        moveTo(displayOrder);
    }

    public static Category create(Long organizationId, String name, @Nullable String description, int displayOrder) {
        return new Category(organizationId, name, description, displayOrder);
    }

    public void update(String name, @Nullable String description) {
        this.name = Texts.required(name, "name", 100);
        this.description = Texts.optional(description, "description", 500);
    }

    public final void moveTo(int displayOrder) {
        if (displayOrder < 0) {
            throw new IllegalArgumentException("displayOrder must be >= 0");
        }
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

    public String getName() {
        return name;
    }

    public @Nullable String getDescription() {
        return description;
    }

    public int getDisplayOrder() {
        return displayOrder;
    }

    public boolean isActive() {
        return active;
    }
}
