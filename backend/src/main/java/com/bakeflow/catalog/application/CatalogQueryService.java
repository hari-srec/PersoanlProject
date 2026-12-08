package com.bakeflow.catalog.application;

import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.SalesChannel;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.catalog.VariantPricing;
import com.bakeflow.catalog.domain.BranchVariantAvailability;
import com.bakeflow.catalog.domain.GstRate;
import com.bakeflow.catalog.domain.HsnCode;
import com.bakeflow.catalog.domain.InstantPeriod;
import com.bakeflow.catalog.domain.Product;
import com.bakeflow.catalog.domain.ProductVariant;
import com.bakeflow.catalog.infrastructure.persistence.BranchVariantAvailabilityRepository;
import com.bakeflow.catalog.infrastructure.persistence.GstRateRepository;
import com.bakeflow.catalog.infrastructure.persistence.HsnCodeRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductVariantRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantCostRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import com.bakeflow.shared.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Implements the published {@link CatalogApi} (ADR-060). */
@Service
public class CatalogQueryService implements CatalogApi {

    private final ProductVariantRepository variants;
    private final ProductRepository products;
    private final HsnCodeRepository hsnCodes;
    private final GstRateRepository rates;
    private final VariantPriceRepository prices;
    private final VariantCostRepository costs;
    private final BranchVariantAvailabilityRepository availability;

    @SuppressWarnings("java:S107")
    public CatalogQueryService(
            ProductVariantRepository variants,
            ProductRepository products,
            HsnCodeRepository hsnCodes,
            GstRateRepository rates,
            VariantPriceRepository prices,
            VariantCostRepository costs,
            BranchVariantAvailabilityRepository availability) {
        this.variants = variants;
        this.products = products;
        this.hsnCodes = hsnCodes;
        this.rates = rates;
        this.prices = prices;
        this.costs = costs;
        this.availability = availability;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VariantPricing> pricingAt(long organizationId, long variantId, Instant at) {
        return variants.findByIdAndOrganizationId(variantId, organizationId)
                .flatMap(variant -> products.findByIdAndOrganizationId(variant.getProductId(), organizationId)
                        .map(product -> {
                            HsnCode hsn = hsnCodes.findByIdAndOrganizationId(product.getHsnCodeId(), organizationId)
                                    .orElseThrow();
                            BigDecimal price = prices.findInForceAt(organizationId, variantId, at)
                                    .map(InstantPeriod::getAmount)
                                    .orElse(null);
                            BigDecimal rate = rates.findInForceOn(
                                            organizationId, hsn.getId(), BusinessTime.businessDate(at))
                                    .map(GstRate::getRate)
                                    .orElse(null);
                            return new VariantPricing(
                                    variantId,
                                    variant.getSku(),
                                    product.getName(),
                                    variant.getName(),
                                    price,
                                    rate,
                                    hsn.getCode(),
                                    variant.isActive() && product.isActive());
                        }));
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isSoldAt(long organizationId, long branchId, long variantId, SalesChannel channel, Instant at) {
        boolean switchedOn = availability
                .findByOrganizationIdAndBranchIdAndVariantId(organizationId, branchId, variantId)
                .map(a -> channel == SalesChannel.POS ? a.isAvailablePos() : a.isAvailableOnline())
                .orElse(false);
        return switchedOn
                && pricingAt(organizationId, variantId, at)
                        .map(VariantPricing::billable)
                        .orElse(false);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<VariantInfo> variantInfo(long organizationId, long variantId) {
        return variants.findByIdAndOrganizationId(variantId, organizationId)
                .flatMap(variant -> products.findByIdAndOrganizationId(variant.getProductId(), organizationId)
                        .map(product -> info(variant, product)));
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, VariantInfo> variantInfos(long organizationId, Collection<Long> variantIds) {
        if (variantIds.isEmpty()) {
            return Map.of();
        }
        List<ProductVariant> found = variants.findAllByOrganizationIdAndIdIn(organizationId, variantIds);
        Map<Long, Product> productsById = products
                .findAllByOrganizationIdAndIdIn(
                        organizationId,
                        found.stream().map(ProductVariant::getProductId).collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        return found.stream()
                .collect(Collectors.toMap(ProductVariant::getId, v -> info(v, productsById.get(v.getProductId()))));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Long> availableVariantIds(long organizationId, long branchId) {
        return availability.findAllByOrganizationIdAndBranchId(organizationId, branchId).stream()
                .filter(a -> a.isAvailablePos() || a.isAvailableOnline())
                .map(BranchVariantAvailability::getVariantId)
                .sorted()
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public Map<Long, Integer> lowStockThresholds(long organizationId, long branchId) {
        return availability.findAllByOrganizationIdAndBranchId(organizationId, branchId).stream()
                .filter(a -> (a.isAvailablePos() || a.isAvailableOnline()) && a.getLowStockThreshold() > 0)
                .collect(Collectors.toMap(
                        BranchVariantAvailability::getVariantId, BranchVariantAvailability::getLowStockThreshold));
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<BigDecimal> standardCostAt(long organizationId, long variantId, Instant at) {
        return costs.findInForceAt(organizationId, variantId, at).map(InstantPeriod::getAmount);
    }

    private static VariantInfo info(ProductVariant variant, Product product) {
        return new VariantInfo(
                variant.getId(),
                product.getId(),
                variant.getSku(),
                product.getName(),
                variant.getName(),
                product.getDefaultShelfLifeHours(),
                product.getStorageType(),
                product.getFoodType(),
                variant.isActive() && product.isActive());
    }
}
