package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.ProductVariant;
import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Variants, scoped by organization. */
public interface ProductVariantRepository extends Repository<ProductVariant, Long> {

    ProductVariant save(ProductVariant variant);

    ProductVariant saveAndFlush(ProductVariant variant);

    Optional<ProductVariant> findByIdAndOrganizationId(Long id, Long organizationId);

    /** Locks the variant row: serialises price and cost changes of this variant (ADR-056). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select v from ProductVariant v where v.id = :id and v.organizationId = :organizationId")
    Optional<ProductVariant> findByIdAndOrganizationIdForUpdate(
            @Param("id") Long id, @Param("organizationId") Long organizationId);

    List<ProductVariant> findAllByOrganizationIdAndProductIdOrderByDisplayOrderAscIdAsc(
            Long organizationId, Long productId);

    List<ProductVariant> findAllByOrganizationIdAndProductIdIn(Long organizationId, Collection<Long> productIds);

    List<ProductVariant> findAllByOrganizationId(Long organizationId);

    List<ProductVariant> findAllByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);

    boolean existsByOrganizationIdAndSku(Long organizationId, String sku);

    boolean existsByProductIdAndName(Long productId, String name);

    boolean existsByProductIdAndNameAndIdNot(Long productId, String name, Long id);
}
