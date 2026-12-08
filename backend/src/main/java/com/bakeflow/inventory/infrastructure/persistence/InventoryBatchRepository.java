package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.InventoryBatch;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Batches, always scoped by organization (ADR-049); locking reads follow the ADR-064 order. */
public interface InventoryBatchRepository extends Repository<InventoryBatch, Long> {

    InventoryBatch save(InventoryBatch batch);

    InventoryBatch saveAndFlush(InventoryBatch batch);

    Optional<InventoryBatch> findByIdAndOrganizationId(Long id, Long organizationId);

    /**
     * Sellable batches of one variant at one branch, locked {@code FOR UPDATE} in FEFO order (ADR-064): active, with
     * available units, expiring after {@code limit} (now, or now + online cut-off).
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from InventoryBatch b where b.organizationId = :organizationId and b.branchId = :branchId"
            + " and b.variantId = :variantId and b.status = com.bakeflow.inventory.domain.BatchStatus.ACTIVE"
            + " and b.available > 0 and b.expiresAt > :limit order by b.expiresAt, b.id")
    List<InventoryBatch> lockSellable(
            @Param("organizationId") Long organizationId,
            @Param("branchId") Long branchId,
            @Param("variantId") Long variantId,
            @Param("limit") Instant limit);

    /** Batches by ID, locked {@code FOR UPDATE} in the global order variant, expiry, ID (ADR-064). */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from InventoryBatch b where b.organizationId = :organizationId and b.id in :ids"
            + " order by b.variantId, b.expiresAt, b.id")
    List<InventoryBatch> lockAllByIds(@Param("organizationId") Long organizationId, @Param("ids") Collection<Long> ids);

    /** Units {@link #lockSellable} would offer, without locking (display only). */
    @Query("select coalesce(sum(b.available), 0) from InventoryBatch b where b.organizationId = :organizationId"
            + " and b.branchId = :branchId and b.variantId = :variantId"
            + " and b.status = com.bakeflow.inventory.domain.BatchStatus.ACTIVE and b.expiresAt > :limit")
    long sumSellable(
            @Param("organizationId") Long organizationId,
            @Param("branchId") Long branchId,
            @Param("variantId") Long variantId,
            @Param("limit") Instant limit);

    /** Batches of a branch that still hold stock (not DEPLETED), for the stock overview. */
    @Query("select b from InventoryBatch b where b.organizationId = :organizationId and b.branchId = :branchId"
            + " and b.status <> com.bakeflow.inventory.domain.BatchStatus.DEPLETED")
    List<InventoryBatch> findOpenByBranch(
            @Param("organizationId") Long organizationId, @Param("branchId") Long branchId);

    List<InventoryBatch> findAllByOrganizationIdAndBranchIdAndVariantIdOrderByExpiresAtAscIdAsc(
            Long organizationId, Long branchId, Long variantId);

    /** Batches with stock that expire on or before {@code until} (including already expired ones). */
    @Query("select b from InventoryBatch b where b.organizationId = :organizationId and b.branchId = :branchId"
            + " and b.available + b.reserved > 0 and b.expiresAt <= :until order by b.expiresAt, b.id")
    List<InventoryBatch> findExpiringBy(
            @Param("organizationId") Long organizationId,
            @Param("branchId") Long branchId,
            @Param("until") Instant until);

    List<InventoryBatch> findAllByOrganizationIdAndIdIn(Long organizationId, Collection<Long> ids);
}
