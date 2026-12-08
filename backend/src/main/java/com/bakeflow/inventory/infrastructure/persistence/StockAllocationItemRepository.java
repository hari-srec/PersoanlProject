package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.StockAllocationItem;
import jakarta.persistence.LockModeType;
import java.util.List;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Insert-only allocation items (OQ-15), scoped by organization. */
public interface StockAllocationItemRepository extends Repository<StockAllocationItem, Long> {

    StockAllocationItem save(StockAllocationItem item);

    /** Items of an allocation in line order, read with {@code FOR SHARE} (latest committed rows, ADR-065). */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select i from StockAllocationItem i where i.organizationId = :organizationId"
            + " and i.allocationId = :allocationId order by i.lineNo, i.id")
    List<StockAllocationItem> findAllForShare(
            @Param("organizationId") Long organizationId, @Param("allocationId") Long allocationId);
}
