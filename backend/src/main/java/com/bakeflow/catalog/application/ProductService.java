package com.bakeflow.catalog.application;

import com.bakeflow.audit.AuditChange;
import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.api.dto.ProductRequest;
import com.bakeflow.catalog.api.dto.ProductResponse;
import com.bakeflow.catalog.api.dto.ProductSummaryResponse;
import com.bakeflow.catalog.api.dto.Ref;
import com.bakeflow.catalog.api.dto.VariantCreateRequest;
import com.bakeflow.catalog.api.dto.VariantResponse;
import com.bakeflow.catalog.api.dto.VariantUpdateRequest;
import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.catalog.domain.Category;
import com.bakeflow.catalog.domain.HsnCode;
import com.bakeflow.catalog.domain.Product;
import com.bakeflow.catalog.domain.ProductImage;
import com.bakeflow.catalog.domain.ProductVariant;
import com.bakeflow.catalog.domain.VariantPrice;
import com.bakeflow.catalog.infrastructure.persistence.CategoryRepository;
import com.bakeflow.catalog.infrastructure.persistence.HsnCodeRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductImageRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductVariantRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.SharedErrorCode;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.error.ValidationException;
import com.bakeflow.shared.web.PageResponse;
import java.time.Clock;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Products and variants (FR-ADM-04, catalog-api.md §5). Responses never contain costs (ADR-057). */
@Service
public class ProductService {

    static final Set<String> SORTABLE = Set.of("name", "createdAt");
    private static final String PRODUCT = "PRODUCT";
    private static final String VARIANT = "VARIANT";

    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final CategoryRepository categories;
    private final HsnCodeRepository hsnCodes;
    private final VariantPriceRepository prices;
    private final ProductImageRepository images;
    private final CatalogScope scope;
    private final AuditRecorder audit;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public ProductService(
            ProductRepository products,
            ProductVariantRepository variants,
            CategoryRepository categories,
            HsnCodeRepository hsnCodes,
            VariantPriceRepository prices,
            ProductImageRepository images,
            CatalogScope scope,
            AuditRecorder audit,
            Clock clock) {
        this.products = products;
        this.variants = variants;
        this.categories = categories;
        this.hsnCodes = hsnCodes;
        this.prices = prices;
        this.images = images;
        this.scope = scope;
        this.audit = audit;
        this.clock = clock;
    }

    // ---------- reads ----------

    @Transactional(readOnly = true)
    public PageResponse<ProductSummaryResponse> list(
            AuthenticatedStaff caller,
            @Nullable Long categoryId,
            @Nullable Boolean active,
            @Nullable String q,
            Pageable pageable) {
        long organizationId = scope.organizationOf(caller);
        for (Sort.Order order : pageable.getSort()) {
            if (!SORTABLE.contains(order.getProperty())) {
                throw ValidationException.of("sort", "must be one of createdAt, name");
            }
        }
        String query = q == null || q.isBlank() ? null : q.trim();
        Page<Product> page = products.search(organizationId, categoryId, active, query, pageable);
        List<Long> ids = page.getContent().stream().map(Product::getId).toList();
        Map<Long, String> categoryNames =
                categories.findAllByOrganizationIdOrderByDisplayOrderAscNameAsc(organizationId).stream()
                        .collect(Collectors.toMap(Category::getId, Category::getName));
        Map<Long, Long> variantCounts = ids.isEmpty()
                ? Map.of()
                : variants.findAllByOrganizationIdAndProductIdIn(organizationId, ids).stream()
                        .collect(Collectors.groupingBy(ProductVariant::getProductId, Collectors.counting()));
        Map<Long, List<ProductImage>> imagesByProduct = ids.isEmpty()
                ? Map.of()
                : images.findAllByOrganizationIdAndProductIdIn(organizationId, ids).stream()
                        .collect(Collectors.groupingBy(ProductImage::getProductId));
        return PageResponse.of(
                page,
                p -> new ProductSummaryResponse(
                        p.getId(),
                        p.getName(),
                        new Ref(p.getCategoryId(), categoryNames.getOrDefault(p.getCategoryId(), "")),
                        p.getFoodType(),
                        p.isActive(),
                        variantCounts.getOrDefault(p.getId(), 0L).intValue(),
                        CatalogViews.mainImageUrl(imagesByProduct.getOrDefault(p.getId(), List.of()))));
    }

    @Transactional(readOnly = true)
    public ProductResponse get(AuthenticatedStaff caller, long productId) {
        long organizationId = scope.organizationOf(caller);
        return response(organizationId, findProduct(organizationId, productId));
    }

    @Transactional(readOnly = true)
    public VariantResponse getVariant(AuthenticatedStaff caller, long variantId) {
        long organizationId = scope.organizationOf(caller);
        return variantResponse(organizationId, findVariant(organizationId, variantId));
    }

    // ---------- products ----------

    @Transactional
    public ProductResponse create(AuthenticatedStaff caller, ProductRequest request) {
        long organizationId = scope.organizationOf(caller);
        List<VariantCreateRequest> newVariants = request.variants() == null ? List.of() : request.variants();
        if (newVariants.isEmpty()) {
            throw ValidationException.of("variants", "must contain at least one variant");
        }
        if (request.version() != null) {
            throw ValidationException.of("version", "must be empty when creating");
        }
        Product.Details details = details(organizationId, request, null);
        requireNameFree(organizationId, details.name(), null);
        Set<String> skus = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (VariantCreateRequest v : newVariants) {
            if (!skus.add(v.sku()) || variants.existsByOrganizationIdAndSku(organizationId, v.sku())) {
                throw skuTaken(v.sku());
            }
            if (!names.add(v.name().trim().toLowerCase())) {
                throw ValidationException.of("variants", "variant names must be unique within the product");
            }
        }
        Product product = products.saveAndFlush(Product.create(organizationId, details));
        for (int i = 0; i < newVariants.size(); i++) {
            VariantCreateRequest v = newVariants.get(i);
            variants.saveAndFlush(ProductVariant.create(organizationId, product.getId(), v.sku(), v.name(), i));
        }
        Map<String, @Nullable Object> after = snapshot(product);
        after.put("skus", newVariants.stream().map(VariantCreateRequest::sku).toList());
        audit.record(AuditEntryRequest.of("PRODUCT_CREATED", PRODUCT, product.getId())
                .withScope(organizationId, null)
                .withChange(null, after)
                .withSummary("Product " + product.getName() + " created with " + newVariants.size() + " variant(s)"));
        return response(organizationId, product);
    }

    @Transactional
    public ProductResponse update(AuthenticatedStaff caller, long productId, ProductRequest request) {
        long organizationId = scope.organizationOf(caller);
        if (request.version() == null) {
            throw ValidationException.of("version", "must not be null");
        }
        if (request.variants() != null) {
            throw ValidationException.of("variants", "are changed through the variant endpoints");
        }
        Product product = findProduct(organizationId, productId);
        StaleVersionException.requireVersion(product.getVersion(), request.version());
        Product.Details details = details(organizationId, request, product.getCategoryId());
        requireNameFree(organizationId, details.name(), productId);
        Map<String, @Nullable Object> before = snapshot(product);
        product.update(details);
        Product saved = products.saveAndFlush(product);
        AuditChange change = AuditChange.between(before, snapshot(saved));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("PRODUCT_UPDATED", PRODUCT, productId)
                    .withScope(organizationId, null)
                    .withChange(change.before(), change.after())
                    .withSummary("Product " + saved.getName() + " updated: "
                            + String.join(", ", change.after().keySet())));
        }
        return response(organizationId, saved);
    }

    @Transactional
    public ProductResponse setActive(AuthenticatedStaff caller, long productId, boolean active, long version) {
        long organizationId = scope.organizationOf(caller);
        Product product = findProduct(organizationId, productId);
        StaleVersionException.requireVersion(product.getVersion(), version);
        if (product.isActive() == active) {
            throw new BusinessRuleException(
                    SharedErrorCode.CONFLICT, "The product is already " + (active ? "active." : "inactive."));
        }
        if (active) {
            product.reactivate();
        } else {
            product.deactivate();
        }
        Product saved = products.saveAndFlush(product);
        audit.record(AuditEntryRequest.of(active ? "PRODUCT_REACTIVATED" : "PRODUCT_DEACTIVATED", PRODUCT, productId)
                .withScope(organizationId, null)
                .withChange(Map.of("active", !active), Map.of("active", active))
                .withSummary("Product " + saved.getName() + (active ? " reactivated" : " deactivated")));
        return response(organizationId, saved);
    }

    // ---------- variants ----------

    @Transactional
    public VariantResponse addVariant(AuthenticatedStaff caller, long productId, VariantCreateRequest request) {
        long organizationId = scope.organizationOf(caller);
        Product product = findProduct(organizationId, productId);
        if (variants.existsByOrganizationIdAndSku(organizationId, request.sku())) {
            throw skuTaken(request.sku());
        }
        if (variants.existsByProductIdAndName(productId, request.name().trim())) {
            throw ValidationException.of("name", "is already used by another variant of this product");
        }
        int order = variants.findAllByOrganizationIdAndProductIdOrderByDisplayOrderAscIdAsc(organizationId, productId)
                .size();
        ProductVariant variant = variants.saveAndFlush(
                ProductVariant.create(organizationId, productId, request.sku(), request.name(), order));
        audit.record(AuditEntryRequest.of("VARIANT_CREATED", VARIANT, variant.getId())
                .withScope(organizationId, null)
                .withChange(null, Map.of("productId", productId, "sku", variant.getSku(), "name", variant.getName()))
                .withSummary("Variant " + variant.getSku() + " added to " + product.getName()));
        return variantResponse(organizationId, variant);
    }

    @Transactional
    public VariantResponse updateVariant(AuthenticatedStaff caller, long variantId, VariantUpdateRequest request) {
        long organizationId = scope.organizationOf(caller);
        ProductVariant variant = findVariant(organizationId, variantId);
        StaleVersionException.requireVersion(variant.getVersion(), request.version());
        if (variants.existsByProductIdAndNameAndIdNot(
                variant.getProductId(), request.name().trim(), variantId)) {
            throw ValidationException.of("name", "is already used by another variant of this product");
        }
        Map<String, @Nullable Object> before =
                Map.of("name", variant.getName(), "displayOrder", variant.getDisplayOrder());
        variant.update(request.name(), request.displayOrder());
        ProductVariant saved = variants.saveAndFlush(variant);
        AuditChange change =
                AuditChange.between(before, Map.of("name", saved.getName(), "displayOrder", saved.getDisplayOrder()));
        if (!change.isEmpty()) {
            audit.record(AuditEntryRequest.of("VARIANT_UPDATED", VARIANT, variantId)
                    .withScope(organizationId, null)
                    .withChange(change.before(), change.after())
                    .withSummary("Variant " + saved.getSku() + " updated"));
        }
        return variantResponse(organizationId, saved);
    }

    @Transactional
    public VariantResponse setVariantActive(AuthenticatedStaff caller, long variantId, boolean active, long version) {
        long organizationId = scope.organizationOf(caller);
        ProductVariant variant = findVariant(organizationId, variantId);
        StaleVersionException.requireVersion(variant.getVersion(), version);
        if (variant.isActive() == active) {
            throw new BusinessRuleException(
                    SharedErrorCode.CONFLICT, "The variant is already " + (active ? "active." : "inactive."));
        }
        if (active) {
            variant.reactivate();
        } else {
            variant.deactivate();
        }
        ProductVariant saved = variants.saveAndFlush(variant);
        audit.record(AuditEntryRequest.of(active ? "VARIANT_REACTIVATED" : "VARIANT_DEACTIVATED", VARIANT, variantId)
                .withScope(organizationId, null)
                .withChange(Map.of("active", !active), Map.of("active", active))
                .withSummary("Variant " + saved.getSku() + (active ? " reactivated" : " deactivated")));
        return variantResponse(organizationId, saved);
    }

    // ---------- helpers ----------

    Product findProduct(long organizationId, long productId) {
        return products.findByIdAndOrganizationId(productId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Product", productId));
    }

    ProductVariant findVariant(long organizationId, long variantId) {
        return variants.findByIdAndOrganizationId(variantId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant", variantId));
    }

    /** Validates references: category and HSN code of the organization; a new or changed category must be active. */
    private Product.Details details(long organizationId, ProductRequest request, @Nullable Long currentCategoryId) {
        Category category = categories
                .findByIdAndOrganizationId(request.categoryId(), organizationId)
                .orElseThrow(() -> ValidationException.of("categoryId", "does not exist"));
        if (!category.isActive() && !request.categoryId().equals(currentCategoryId)) {
            throw new BusinessRuleException(
                    CatalogErrorCode.CATEGORY_INACTIVE, "Category " + category.getName() + " is inactive.");
        }
        HsnCode hsn = hsnCodes.findByIdAndOrganizationId(request.hsnCodeId(), organizationId)
                .orElseThrow(() -> ValidationException.of("hsnCodeId", "does not exist"));
        return new Product.Details(
                category.getId(),
                hsn.getId(),
                request.name(),
                request.description(),
                request.foodType(),
                request.storageType(),
                request.defaultShelfLifeHours(),
                request.allergens() == null ? List.of() : request.allergens());
    }

    private void requireNameFree(long organizationId, String name, @Nullable Long exceptId) {
        String trimmed = name.trim();
        boolean taken = exceptId == null
                ? products.existsByOrganizationIdAndName(organizationId, trimmed)
                : products.existsByOrganizationIdAndNameAndIdNot(organizationId, trimmed, exceptId);
        if (taken) {
            throw new BusinessRuleException(
                    CatalogErrorCode.PRODUCT_NAME_TAKEN, "A product named " + trimmed + " already exists.");
        }
    }

    private static BusinessRuleException skuTaken(String sku) {
        return new BusinessRuleException(CatalogErrorCode.SKU_TAKEN, "SKU " + sku + " is already used.");
    }

    ProductResponse response(long organizationId, Product product) {
        Instant now = clock.instant();
        List<ProductVariant> productVariants = variants.findAllByOrganizationIdAndProductIdOrderByDisplayOrderAscIdAsc(
                organizationId, product.getId());
        Map<Long, List<VariantPrice>> pricesByVariant = productVariants.isEmpty()
                ? Map.of()
                : prices
                        .findCurrentAndScheduled(
                                organizationId,
                                productVariants.stream()
                                        .map(ProductVariant::getId)
                                        .toList(),
                                now)
                        .stream()
                        .collect(Collectors.groupingBy(VariantPrice::getVariantId));
        String categoryName = categories
                .findByIdAndOrganizationId(product.getCategoryId(), organizationId)
                .map(Category::getName)
                .orElse("");
        String hsnCode = hsnCodes.findByIdAndOrganizationId(product.getHsnCodeId(), organizationId)
                .map(HsnCode::getCode)
                .orElse("");
        return new ProductResponse(
                product.getId(),
                product.getName(),
                product.getDescription(),
                new Ref(product.getCategoryId(), categoryName),
                new Ref(product.getHsnCodeId(), hsnCode),
                product.getFoodType(),
                product.getStorageType(),
                product.getDefaultShelfLifeHours(),
                List.copyOf(product.getAllergens()),
                product.isActive(),
                productVariants.stream()
                        .map(v -> CatalogViews.variant(v, pricesByVariant.getOrDefault(v.getId(), List.of()), now))
                        .toList(),
                images
                        .findAllByOrganizationIdAndProductIdOrderByDisplayOrderAscIdAsc(organizationId, product.getId())
                        .stream()
                        .map(CatalogViews::image)
                        .toList(),
                product.getVersion(),
                Objects.requireNonNull(product.getCreatedAt()),
                Objects.requireNonNull(product.getUpdatedAt()));
    }

    VariantResponse variantResponse(long organizationId, ProductVariant variant) {
        Instant now = clock.instant();
        return CatalogViews.variant(
                variant, prices.findCurrentAndScheduled(organizationId, List.of(variant.getId()), now), now);
    }

    private static Map<String, @Nullable Object> snapshot(Product p) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("name", p.getName());
        snapshot.put("description", p.getDescription());
        snapshot.put("categoryId", p.getCategoryId());
        snapshot.put("hsnCodeId", p.getHsnCodeId());
        snapshot.put("foodType", p.getFoodType().name());
        snapshot.put("storageType", p.getStorageType().name());
        snapshot.put("defaultShelfLifeHours", p.getDefaultShelfLifeHours());
        snapshot.put("allergens", p.getAllergens().stream().map(Enum::name).toList());
        return snapshot;
    }
}
