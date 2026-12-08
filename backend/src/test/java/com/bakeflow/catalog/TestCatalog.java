package com.bakeflow.catalog;

import com.bakeflow.catalog.domain.Allergen;
import com.bakeflow.catalog.domain.Category;
import com.bakeflow.catalog.domain.GstRate;
import com.bakeflow.catalog.domain.HsnCode;
import com.bakeflow.catalog.domain.Product;
import com.bakeflow.catalog.domain.ProductVariant;
import com.bakeflow.catalog.domain.VariantPrice;
import com.bakeflow.catalog.infrastructure.persistence.CategoryRepository;
import com.bakeflow.catalog.infrastructure.persistence.GstRateRepository;
import com.bakeflow.catalog.infrastructure.persistence.HsnCodeRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductVariantRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.springframework.stereotype.Component;

/** Builds catalog data for integration tests through the repositories (rules of the services not applied). */
@Component
public class TestCatalog {

    private final CategoryRepository categories;
    private final HsnCodeRepository hsnCodes;
    private final GstRateRepository rates;
    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final VariantPriceRepository prices;

    public TestCatalog(
            CategoryRepository categories,
            HsnCodeRepository hsnCodes,
            GstRateRepository rates,
            ProductRepository products,
            ProductVariantRepository variants,
            VariantPriceRepository prices) {
        this.categories = categories;
        this.hsnCodes = hsnCodes;
        this.rates = rates;
        this.products = products;
        this.variants = variants;
        this.prices = prices;
    }

    /** A category, an HSN code with a rate from 2026-01-01, a product and one variant with a price from 2026-01-01. */
    public record Item(Category category, HsnCode hsnCode, Product product, ProductVariant variant) {}

    public static String unique(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase();
    }

    public Item item(long organizationId, String name, boolean priced) {
        Category category = categories.save(Category.create(organizationId, unique("Cat"), null, 0));
        HsnCode hsn = hsnCodes.save(HsnCode.create(
                organizationId, String.valueOf(10_000_000 + (int) (Math.random() * 89_999_999)), "Test"));
        rates.save(GstRate.open(organizationId, hsn.getId(), new BigDecimal("5.00"), LocalDate.of(2026, 1, 1)));
        Product product = products.save(Product.create(
                organizationId,
                new Product.Details(
                        category.getId(),
                        hsn.getId(),
                        name + " " + unique(""),
                        null,
                        FoodType.VEG,
                        StorageType.AMBIENT,
                        24,
                        List.of(Allergen.GLUTEN))));
        ProductVariant variant =
                variants.save(ProductVariant.create(organizationId, product.getId(), unique("SKU"), "Regular", 0));
        if (priced) {
            prices.save(VariantPrice.open(
                    organizationId, variant.getId(), new BigDecimal("100.00"), Instant.parse("2026-01-01T00:00:00Z")));
        }
        return new Item(category, hsn, product, variant);
    }
}
