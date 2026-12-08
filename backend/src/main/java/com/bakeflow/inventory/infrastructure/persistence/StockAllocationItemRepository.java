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

    /**
     * Items of an allocation in line order, <b>without</b> a lock: a {@code FOR SHARE} read takes next-key locks at the
     * end of the items index and deadlocked with concurrent allocations (found by RandomisedInventoryIT). Callers
     * compare the sum with {@code stock_allocation.total_quantity}, read under the header's row lock (ADR-065).
     */
    List<StockAllocationItem> findAllByOrganizationIdAndAllocationIdOrderByLineNoAscIdAsc(
            Long organizationId, Long allocationId);

    /**
     * Items read with {@code FOR SHARE}, for replays only: a replay's snapshot predates the original allocation it
     * waited for, and it holds no batch locks, so its shared range lock cannot be part of a deadlock cycle.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select i from StockAllocationItem i where i.organizationId = :organizationId"
            + " and i.allocationId = :allocationId order by i.lineNo, i.id")
    List<StockAllocationItem> findAllForReplay(
            @Param("organizationId") Long organizationId, @Param("allocationId") Long allocationId);
}
