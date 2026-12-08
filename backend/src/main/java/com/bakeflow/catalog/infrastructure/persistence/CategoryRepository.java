package com.bakeflow.catalog.infrastructure.persistence;

import com.bakeflow.catalog.domain.Category;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Categories, always scoped by organization (ADR-049). */
public interface CategoryRepository extends Repository<Category, Long> {

    Category save(Category category);

    Category saveAndFlush(Category category);

    Optional<Category> findByIdAndOrganizationId(Long id, Long organizationId);

    List<Category> findAllByOrganizationIdOrderByDisplayOrderAscNameAsc(Long organizationId);

    boolean existsByOrganizationIdAndName(Long organizationId, String name);

    boolean existsByOrganizationIdAndNameAndIdNot(Long organizationId, String name, Long id);

    @Query("select coalesce(max(c.displayOrder) + 1, 0) from Category c where c.organizationId = :organizationId")
    int nextDisplayOrder(@Param("organizationId") Long organizationId);
}
