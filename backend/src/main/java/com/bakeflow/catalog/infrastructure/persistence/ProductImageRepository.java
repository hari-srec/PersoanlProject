package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.ProductImage;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/** Image metadata. The public read path looks images up by their random key only (ADR-059). */
public interface ProductImageRepository extends Repository<ProductImage, Long> {

    ProductImage save(ProductImage image);

    void delete(ProductImage image);

    Optional<ProductImage> findByIdAndOrganizationIdAndProductId(Long id, Long organizationId, Long productId);

    List<ProductImage> findAllByOrganizationIdAndProductIdOrderByDisplayOrderAscIdAsc(
            Long organizationId, Long productId);

    List<ProductImage> findAllByOrganizationIdAndProductIdIn(Long organizationId, Collection<Long> productIds);

    long countByOrganizationIdAndProductId(Long organizationId, Long productId);

    /** Public read by unguessable key; not organization-scoped by design (ADR-059). */
    Optional<ProductImage> findByStorageKey(String storageKey);
}
