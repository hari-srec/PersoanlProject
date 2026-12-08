package com.bakeflow.catalog.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import com.bakeflow.catalog.FoodType;
import com.bakeflow.catalog.StorageType;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CatalogEntitiesTest {

    private static final Instant NOW = Instant.parse("2026-12-08T05:30:00Z");

    private static Product.Details details(int shelfLife) {
        return new Product.Details(
                1L,
                2L,
                " Black Forest Cake ",
                null,
                FoodType.EGG,
                StorageType.CHILLED,
                shelfLife,
                List.of(Allergen.MILK, Allergen.GLUTEN, Allergen.EGG));
    }

    @Test
    void productRulesAndAllergensInDeclarationOrder() {
        Product product = Product.create(1L, details(48));
        assertThat(product.getName()).isEqualTo("Black Forest Cake");
        assertThat(product.getAllergens()).containsExactly(Allergen.GLUTEN, Allergen.MILK, Allergen.EGG);
        assertThat(product.isActive()).isTrue();
        assertThatIllegalArgumentException().isThrownBy(() -> Product.create(1L, details(0)));
        assertThatIllegalArgumentException().isThrownBy(() -> Product.create(1L, details(8761)));
        product.update(new Product.Details(1L, 2L, "BF", "d", FoodType.VEG, StorageType.AMBIENT, 8760, List.of()));
        assertThat(product.getAllergens()).isEmpty();
        product.deactivate();
        assertThat(product.isActive()).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = {"cake-bf-500", "-CAKE", "C", "CAKE_BF", "CAKE BF", "ÇAKE"})
    void skuMustBeUpperCaseLettersDigitsAndHyphens(String sku) {
        assertThatIllegalArgumentException().isThrownBy(() -> ProductVariant.create(1L, 2L, sku, "500 g", 0));
    }

    @Test
    void variantKeepsItsSku() {
        ProductVariant variant = ProductVariant.create(1L, 2L, "CAKE-BF-500", " 500 g ", 0);
        variant.update("Half kilo", 3);
        assertThat(variant.getSku()).isEqualTo("CAKE-BF-500");
        assertThat(variant.getName()).isEqualTo("Half kilo");
        assertThat(ProductVariant.class.getMethods())
                .extracting(m -> m.getName())
                .doesNotContain("setSku");
    }

    @Test
    void pricesArePositiveCostsNonNegativeAndRounded() {
        assertThat(VariantPrice.open(1L, 2L, new BigDecimal("179.5"), NOW).getAmount())
                .isEqualByComparingTo("179.50");
        assertThatIllegalArgumentException().isThrownBy(() -> VariantPrice.open(1L, 2L, BigDecimal.ZERO, NOW));
        assertThatIllegalArgumentException().isThrownBy(() -> VariantPrice.open(1L, 2L, new BigDecimal("-1"), NOW));
        assertThat(VariantCost.open(1L, 2L, BigDecimal.ZERO, NOW).getAmount()).isEqualByComparingTo("0.00");
        assertThatIllegalArgumentException().isThrownBy(() -> VariantCost.open(1L, 2L, new BigDecimal("-0.01"), NOW));
    }

    @Test
    void periodsCloseAndReopen() {
        VariantPrice price = VariantPrice.open(1L, 2L, new BigDecimal("450"), NOW);
        assertThatIllegalArgumentException().isThrownBy(() -> price.closeAt(NOW));
        price.closeAt(NOW.plusSeconds(60));
        assertThat(price.appliesAt(NOW.plusSeconds(59))).isTrue();
        assertThat(price.appliesAt(NOW.plusSeconds(60))).isFalse();
        assertThat(price.statusAt(NOW.plusSeconds(61))).isEqualTo(PeriodStatus.PAST);
        price.reopen();
        assertThat(price.getEffectiveTo()).isNull();
        assertThat(price.getBranchId()).isNull();

        GstRate rate = GstRate.open(1L, 2L, new BigDecimal("5"), LocalDate.of(2026, 12, 8));
        assertThat(rate.getRate()).isEqualByComparingTo("5.00");
        rate.closeAt(LocalDate.of(2027, 4, 1));
        assertThat(rate.appliesOn(LocalDate.of(2027, 3, 31))).isTrue();
        assertThat(rate.appliesOn(LocalDate.of(2027, 4, 1))).isFalse();
        assertThatIllegalArgumentException().isThrownBy(() -> rate.closeAt(LocalDate.of(2026, 12, 8)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> GstRate.open(1L, 2L, new BigDecimal("100"), LocalDate.of(2026, 12, 8)));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> GstRate.open(1L, 2L, new BigDecimal("-1"), LocalDate.of(2026, 12, 8)));
    }

    @Test
    void categoryHsnAndAvailabilityRules() {
        Category category = Category.create(1L, " Cakes ", " ", 0);
        assertThat(category.getName()).isEqualTo("Cakes");
        assertThat(category.getDescription()).isNull();
        assertThatIllegalArgumentException().isThrownBy(() -> category.moveTo(-1));
        category.deactivate();
        assertThat(category.isActive()).isFalse();

        assertThat(HsnCode.create(1L, "19059010", "Bakery").getCode()).isEqualTo("19059010");
        for (String bad : new String[] {"190", "19059", "1905901", "190590100", "19A5"}) {
            assertThatIllegalArgumentException().isThrownBy(() -> HsnCode.create(1L, bad, "x"));
        }

        BranchVariantAvailability availability = BranchVariantAvailability.of(1L, 2L, 3L);
        availability.set(true, false, 5);
        assertThat(availability.isAvailablePos()).isTrue();
        assertThat(availability.getLowStockThreshold()).isEqualTo(5);
        assertThatIllegalArgumentException().isThrownBy(() -> availability.set(true, true, -1));
        assertThatIllegalArgumentException()
                .isThrownBy(() -> new ProductImage(1L, 2L, "../x.jpg", "image/jpeg", 1, 1, 1, 0));
        assertThat(CatalogErrorCode.VARIANT_NOT_SELLABLE.code()).isEqualTo("CATALOG_VARIANT_NOT_SELLABLE");
    }
}
