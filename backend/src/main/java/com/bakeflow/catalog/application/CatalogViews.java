package com.bakeflow.catalog.application;

import com.bakeflow.catalog.api.dto.CostResponse;
import com.bakeflow.catalog.api.dto.ImageResponse;
import com.bakeflow.catalog.api.dto.PriceResponse;
import com.bakeflow.catalog.api.dto.VariantResponse;
import com.bakeflow.catalog.domain.PeriodStatus;
import com.bakeflow.catalog.domain.ProductImage;
import com.bakeflow.catalog.domain.ProductVariant;
import com.bakeflow.catalog.domain.VariantCost;
import com.bakeflow.catalog.domain.VariantPrice;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/** Entity → response helpers shared by the catalog services. Cost responses are built only by the pricing service. */
final class CatalogViews {

    static final String IMAGE_URL_PREFIX = "/api/v1/product-images/";

    private CatalogViews() {}

    static PriceResponse price(VariantPrice p, Instant now) {
        return new PriceResponse(p.getId(), p.getAmount(), p.getEffectiveFrom(), p.getEffectiveTo(), p.statusAt(now));
    }

    static CostResponse cost(VariantCost c, Instant now) {
        return new CostResponse(c.getId(), c.getAmount(), c.getEffectiveFrom(), c.getEffectiveTo(), c.statusAt(now));
    }

    /** {@code prices}: current and scheduled periods of this variant (any order). */
    static VariantResponse variant(ProductVariant v, List<VariantPrice> prices, Instant now) {
        PriceResponse current = null;
        PriceResponse next = null;
        for (VariantPrice p : prices.stream()
                .sorted(Comparator.comparing(VariantPrice::getEffectiveFrom))
                .toList()) {
            PeriodStatus status = p.statusAt(now);
            if (status == PeriodStatus.CURRENT) {
                current = price(p, now);
            } else if (status == PeriodStatus.SCHEDULED && next == null) {
                next = price(p, now);
            }
        }
        return new VariantResponse(
                v.getId(),
                v.getProductId(),
                v.getSku(),
                v.getName(),
                v.getDisplayOrder(),
                v.isActive(),
                current,
                next,
                v.getVersion(),
                Objects.requireNonNull(v.getCreatedAt()),
                Objects.requireNonNull(v.getUpdatedAt()));
    }

    static ImageResponse image(ProductImage i) {
        return new ImageResponse(
                Objects.requireNonNull(i.getId()),
                IMAGE_URL_PREFIX + i.getStorageKey(),
                i.getContentType(),
                i.getWidth(),
                i.getHeight(),
                i.getDisplayOrder());
    }

    static @Nullable String mainImageUrl(List<ProductImage> images) {
        return images.stream()
                .min(Comparator.comparingInt(ProductImage::getDisplayOrder)
                        .thenComparing(i -> Objects.requireNonNull(i.getId())))
                .map(i -> IMAGE_URL_PREFIX + i.getStorageKey())
                .orElse(null);
    }
}
