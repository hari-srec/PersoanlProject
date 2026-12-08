package com.bakeflow.catalog.application;

import com.bakeflow.audit.AuditChange;
import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.api.dto.CategoryRequest;
import com.bakeflow.catalog.api.dto.CategoryResponse;
import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.catalog.domain.Category;
import com.bakeflow.catalog.infrastructure.persistence.CategoryRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.SharedErrorCode;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.error.ValidationException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Categories of the caller's organization (FR-ADM-05, catalog-api.md §3). */
@Service
public class CategoryService {

    private static final String CATEGORY = "CATEGORY";

    private final CategoryRepository categories;
    private final ProductRepository products;
    private final CatalogScope scope;
    private final AuditRecorder audit;

    public CategoryService(
            CategoryRepository categories, ProductRepository products, CatalogScope scope, AuditRecorder audit) {
        this.categories = categories;
        this.products = products;
        this.scope = scope;
        this.audit = audit;
    }

    /** {@code active}: {@code true}, {@code false} or {@code null} for all; sorted by display order, then name. */
    @Transactional(readOnly = true)
    public List<CategoryResponse> list(AuthenticatedStaff caller, @Nullable Boolean active) {
        long organizationId = scope.organizationOf(caller);
        return categories.findAllByOrganizationIdOrderByDisplayOrderAscNameAsc(organizationId).stream()
                .filter(c -> active == null || c.isActive() == active)
                .map(c -> response(c, organizationId))
                .toList();
    }

    @Transactional(readOnly = true)
    public CategoryResponse get(AuthenticatedStaff caller, long categoryId) {
        long organizationId = scope.organizationOf(caller);
        return response(find(organizationId, categoryId), organizationId);
    }

    @Transactional
    public CategoryResponse create(AuthenticatedStaff caller, CategoryRequest request) {
        long organizationId = scope.organizationOf(caller);
        requireNameFree(organizationId, request.name(), null);
        Category category = categories.saveAndFlush(Category.create(
                organizationId, request.name(), request.description(), categories.nextDisplayOrder(organizationId)));
        audit.record(AuditEntryRequest.of("CATEGORY_CREATED", CATEGORY, category.getId())
                .withScope(organizationId, null)
                .withChange(null, snapshot(category))
                .withSummary("Category " + category.getName() + " created"));
        return response(category, organizationId);
    }

    @Transactional
    public CategoryResponse update(AuthenticatedStaff caller, long categoryId, CategoryRequest request) {
        long organizationId = scope.organizationOf(caller);
        if (request.version() == null) {
            throw ValidationException.of("version", "must not be null");
        }
        Category category = find(organizationId, categoryId);
        StaleVersionException.requireVersion(category.getVersion(), request.version());
        requireNameFree(organizationId, request.name(), categoryId);
        Map<String, @Nullable Object> before = snapshot(category);
        category.update(request.name(), request.description());
        Category saved = categories.saveAndFlush(category);
        AuditChange change = AuditChange.between(before, snapshot(saved));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("CATEGORY_UPDATED", CATEGORY, categoryId)
                    .withScope(organizationId, null)
                    .withChange(change.before(), change.after())
                    .withSummary("Category " + saved.getName() + " updated"));
        }
        return response(saved, organizationId);
    }

    @Transactional
    public CategoryResponse setActive(AuthenticatedStaff caller, long categoryId, boolean active, long version) {
        long organizationId = scope.organizationOf(caller);
        Category category = find(organizationId, categoryId);
        StaleVersionException.requireVersion(category.getVersion(), version);
        if (category.isActive() == active) {
            throw new BusinessRuleException(
                    SharedErrorCode.CONFLICT, "The category is already " + (active ? "active." : "inactive."));
        }
        if (active) {
            category.reactivate();
        } else {
            category.deactivate();
        }
        Category saved = categories.saveAndFlush(category);
        audit.record(
                AuditEntryRequest.of(active ? "CATEGORY_REACTIVATED" : "CATEGORY_DEACTIVATED", CATEGORY, categoryId)
                        .withScope(organizationId, null)
                        .withChange(Map.of("active", !active), Map.of("active", active))
                        .withSummary("Category " + saved.getName() + (active ? " reactivated" : " deactivated")));
        return response(saved, organizationId);
    }

    /** Sets the display order; the list must contain every category of the organization exactly once. */
    @Transactional
    public List<CategoryResponse> reorder(AuthenticatedStaff caller, List<Long> categoryIds) {
        long organizationId = scope.organizationOf(caller);
        List<Category> all = categories.findAllByOrganizationIdOrderByDisplayOrderAscNameAsc(organizationId);
        Set<Long> existing = new HashSet<>();
        all.forEach(c -> existing.add(c.getId()));
        if (categoryIds.size() != all.size() || !existing.equals(new HashSet<>(categoryIds))) {
            throw ValidationException.of("categoryIds", "must list every category of the organization exactly once");
        }
        List<Long> before = all.stream().map(Category::getId).toList();
        Map<Long, Category> byId = new LinkedHashMap<>();
        all.forEach(c -> byId.put(c.getId(), c));
        for (int i = 0; i < categoryIds.size(); i++) {
            Objects.requireNonNull(byId.get(categoryIds.get(i))).moveTo(i);
        }
        all.forEach(categories::save);
        audit.record(AuditEntryRequest.of("CATEGORIES_REORDERED", CATEGORY, null)
                .withScope(organizationId, null)
                .withChange(Map.of("order", before), Map.of("order", categoryIds))
                .withSummary("Categories reordered"));
        return categoryIds.stream()
                .map(id -> response(Objects.requireNonNull(byId.get(id)), organizationId))
                .toList();
    }

    Category find(long organizationId, long categoryId) {
        return categories
                .findByIdAndOrganizationId(categoryId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Category", categoryId));
    }

    private void requireNameFree(long organizationId, String name, @Nullable Long exceptId) {
        String trimmed = name.trim();
        boolean taken = exceptId == null
                ? categories.existsByOrganizationIdAndName(organizationId, trimmed)
                : categories.existsByOrganizationIdAndNameAndIdNot(organizationId, trimmed, exceptId);
        if (taken) {
            throw new BusinessRuleException(
                    CatalogErrorCode.CATEGORY_NAME_TAKEN, "A category named " + trimmed + " already exists.");
        }
    }

    private CategoryResponse response(Category c, long organizationId) {
        return new CategoryResponse(
                c.getId(),
                c.getName(),
                c.getDescription(),
                c.getDisplayOrder(),
                c.isActive(),
                products.countByOrganizationIdAndCategoryId(organizationId, c.getId()),
                c.getVersion(),
                Objects.requireNonNull(c.getCreatedAt()),
                Objects.requireNonNull(c.getUpdatedAt()));
    }

    private static Map<String, @Nullable Object> snapshot(Category c) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("name", c.getName());
        snapshot.put("description", c.getDescription());
        return snapshot;
    }
}
