package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.Product;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Products, scoped by organization. */
public interface ProductRepository extends Repository<Product, Long> {

    Product save(Product product);

    Product saveAndFlush(Product product);

    Optional<Product> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Product> findAllByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);

    List<Product> findAllByOrganizationId(Long organizationId);

    boolean existsByOrganizationIdAndName(Long organizationId, String name);

    boolean existsByOrganizationIdAndNameAndIdNot(Long organizationId, String name, Long id);

    long countByOrganizationIdAndCategoryId(Long organizationId, Long categoryId);

    /** Optional filters: category, active, name contains {@code q} (case-insensitive by collation). */
    @Query("select p from Product p where p.organizationId = :organizationId"
            + " and (:categoryId is null or p.categoryId = :categoryId)"
            + " and (:active is null or p.active = :active)"
            + " and (:q is null or p.name like concat('%', :q, '%'))")
    Page<Product> search(
            @Param("organizationId") Long organizationId,
            @Param("categoryId") @Nullable Long categoryId,
            @Param("active") @Nullable Boolean active,
            @Param("q") @Nullable String q,
            Pageable pageable);
}
