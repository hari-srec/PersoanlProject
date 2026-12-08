package com.bakeflow.catalog.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.api.dto.AvailabilityRequest;
import com.bakeflow.catalog.api.dto.BranchCatalogItemResponse;
import com.bakeflow.catalog.domain.BranchVariantAvailability;
import com.bakeflow.catalog.domain.CatalogErrorCode;
import com.bakeflow.catalog.domain.Category;
import com.bakeflow.catalog.domain.GstRate;
import com.bakeflow.catalog.domain.Product;
import com.bakeflow.catalog.domain.ProductVariant;
import com.bakeflow.catalog.domain.VariantPrice;
import com.bakeflow.catalog.infrastructure.persistence.BranchVariantAvailabilityRepository;
import com.bakeflow.catalog.infrastructure.persistence.CategoryRepository;
import com.bakeflow.catalog.infrastructure.persistence.GstRateRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductVariantRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import com.bakeflow.shared.error.BusinessRuleException;
import com.bakeflow.shared.error.ResourceNotFoundException;
import com.bakeflow.shared.error.StaleVersionException;
import com.bakeflow.shared.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * A branch's catalog (FR-BR-01, FR-BR-02). Branch scope is enforced before these methods run (access-rule
 * interceptor, ADR-048); every query is still organization-scoped. Switching a channel on needs a sellable variant
 * (ADR-058).
 */
@Service
public class BranchCatalogService {

    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final CategoryRepository categories;
    private final VariantPriceRepository prices;
    private final GstRateRepository rates;
    private final BranchVariantAvailabilityRepository availability;
    private final CatalogScope scope;
    private final AuditRecorder audit;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    public BranchCatalogService(
            ProductRepository products,
            ProductVariantRepository variants,
            CategoryRepository categories,
            VariantPriceRepository prices,
            GstRateRepository rates,
            BranchVariantAvailabilityRepository availability,
            CatalogScope scope,
            AuditRecorder audit,
            Clock clock) {
        this.products = products;
        this.variants = variants;
        this.categories = categories;
        this.prices = prices;
        this.rates = rates;
        this.availability = availability;
        this.scope = scope;
        this.audit = audit;
        this.clock = clock;
    }

    /** Every active variant of active products, sorted by category order, product name, variant order. */
    @Transactional(readOnly = true)
    public List<BranchCatalogItemResponse> list(AuthenticatedStaff caller, long branchId, boolean availableOnly) {
        long organizationId = scope.organizationOf(caller);
        Instant now = clock.instant();
        LocalDate today = BusinessTime.businessDate(now);
        Map<Long, Product> productsById = products.findAllByOrganizationId(organizationId).stream()
                .filter(Product::isActive)
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        List<ProductVariant> active = variants.findAllByOrganizationId(organizationId).stream()
                .filter(v -> v.isActive() && productsById.containsKey(v.getProductId()))
                .toList();
        if (active.isEmpty()) {
            return List.of();
        }
        Map<Long, Category> categoriesById =
                categories.findAllByOrganizationIdOrderByDisplayOrderAscNameAsc(organizationId).stream()
                        .collect(Collectors.toMap(Category::getId, Function.identity()));
        Map<Long, BigDecimal> currentPrices = prices
                .findCurrentAndScheduled(
                        organizationId,
                        active.stream().map(ProductVariant::getId).toList(),
                        now)
                .stream()
                .filter(p -> p.appliesAt(now))
                .collect(Collectors.toMap(VariantPrice::getVariantId, VariantPrice::getAmount, (a, b) -> a));
        Set<Long> ratedHsnCodes = rates
                .findAllByOrganizationIdAndHsnCodeIdIn(
                        organizationId,
                        productsById.values().stream()
                                .map(Product::getHsnCodeId)
                                .collect(Collectors.toSet()))
                .stream()
                .filter(r -> r.appliesOn(today))
                .map(GstRate::getHsnCodeId)
                .collect(Collectors.toSet());
        Map<Long, BranchVariantAvailability> rows =
                availability.findAllByOrganizationIdAndBranchId(organizationId, branchId).stream()
                        .collect(Collectors.toMap(BranchVariantAvailability::getVariantId, Function.identity()));
        Comparator<ProductVariant> order = Comparator.comparingInt(
                        (ProductVariant v) -> categoryOf(categoriesById, productsById.get(v.getProductId()))
                                .getDisplayOrder())
                .thenComparing(v -> productsById.get(v.getProductId()).getName(), String.CASE_INSENSITIVE_ORDER)
                .thenComparingInt(ProductVariant::getDisplayOrder)
                .thenComparing(ProductVariant::getId);
        return active.stream()
                .sorted(order)
                .map(v -> {
                    Product product = productsById.get(v.getProductId());
                    Category category = categoryOf(categoriesById, product);
                    BranchVariantAvailability row = rows.get(v.getId());
                    BigDecimal price = currentPrices.get(v.getId());
                    return new BranchCatalogItemResponse(
                            v.getId(),
                            v.getSku(),
                            product.getId(),
                            product.getName(),
                            v.getName(),
                            category.getId(),
                            category.getName(),
                            product.getFoodType(),
                            product.getDefaultShelfLifeHours(),
                            price,
                            price != null && ratedHsnCodes.contains(product.getHsnCodeId()),
                            row != null && row.isAvailablePos(),
                            row != null && row.isAvailableOnline(),
                            row == null ? 0 : row.getLowStockThreshold(),
                            row == null ? null : row.getVersion());
                })
                .filter(item -> !availableOnly || item.availablePos() || item.availableOnline())
                .toList();
    }

    /** Sets availability and the low-stock threshold; switching a channel on needs a sellable variant (ADR-058). */
    @Transactional
    public BranchCatalogItemResponse update(
            AuthenticatedStaff caller, long branchId, long variantId, AvailabilityRequest request) {
        long organizationId = scope.organizationOf(caller);
        ProductVariant variant = variants.findByIdAndOrganizationId(variantId, organizationId)
                .orElseThrow(() -> new ResourceNotFoundException("Variant", variantId));
        Product product = products.findByIdAndOrganizationId(variant.getProductId(), organizationId)
                .orElseThrow();
        BranchVariantAvailability row = availability
                .findByOrganizationIdAndBranchIdAndVariantId(organizationId, branchId, variantId)
                .orElse(null);
        if (row == null ? request.version() != null : request.version() == null) {
            throw new StaleVersionException();
        }
        if (row != null) {
            StaleVersionException.requireVersion(row.getVersion(), request.version());
        }
        boolean switchingOn = (request.availablePos() && (row == null || !row.isAvailablePos()))
                || (request.availableOnline() && (row == null || !row.isAvailableOnline()));
        if (switchingOn) {
            requireSellable(organizationId, variant, product);
        }
        Map<String, @Nullable Object> before = row == null ? null : snapshot(row);
        BranchVariantAvailability target =
                row == null ? BranchVariantAvailability.of(organizationId, branchId, variantId) : row;
        target.set(request.availablePos(), request.availableOnline(), request.lowStockThreshold());
        BranchVariantAvailability saved = availability.saveAndFlush(target);
        audit.record(AuditEntryRequest.of("BRANCH_AVAILABILITY_CHANGED", "BRANCH_VARIANT_AVAILABILITY", saved.getId())
                .withScope(organizationId, branchId)
                .withChange(before, snapshotWithSku(saved, variant))
                .withSummary("Availability of " + variant.getSku() + " changed"));
        return list(caller, branchId, false).stream()
                .filter(i -> i.variantId() == variantId)
                .findFirst()
                .orElseThrow();
    }

    private void requireSellable(long organizationId, ProductVariant variant, Product product) {
        if (!variant.isActive() || !product.isActive()) {
            throw new BusinessRuleException(
                    CatalogErrorCode.VARIANT_INACTIVE, "Variant " + variant.getSku() + " or its product is inactive.");
        }
        Instant now = clock.instant();
        boolean priced =
                prices.findInForceAt(organizationId, variant.getId(), now).isPresent();
        boolean taxed = rates.findInForceOn(organizationId, product.getHsnCodeId(), BusinessTime.businessDate(now))
                .isPresent();
        if (!priced || !taxed) {
            throw new BusinessRuleException(
                    CatalogErrorCode.VARIANT_NOT_SELLABLE,
                    "Variant " + variant.getSku()
                            + " needs a current price and a current GST rate before it can be sold.");
        }
    }

    private static Category categoryOf(Map<Long, Category> categoriesById, Product product) {
        Category category = categoriesById.get(product.getCategoryId());
        if (category == null) {
            throw new IllegalStateException("category of product " + product.getId() + " missing");
        }
        return category;
    }

    private static Map<String, @Nullable Object> snapshot(BranchVariantAvailability a) {
        Map<String, @Nullable Object> snapshot = new LinkedHashMap<>();
        snapshot.put("availablePos", a.isAvailablePos());
        snapshot.put("availableOnline", a.isAvailableOnline());
        snapshot.put("lowStockThreshold", a.getLowStockThreshold());
        return snapshot;
    }

    private static Map<String, @Nullable Object> snapshotWithSku(BranchVariantAvailability a, ProductVariant v) {
        Map<String, @Nullable Object> snapshot = snapshot(a);
        snapshot.put("sku", v.getSku());
        return snapshot;
    }
}
