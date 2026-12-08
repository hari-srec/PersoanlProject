package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.InventoryBatch;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Batches, always scoped by organization (ADR-049); locking reads follow the ADR-064 order. */
public interface InventoryBatchRepository extends Repository<InventoryBatch, Long> {

    InventoryBatch save(InventoryBatch batch);

    InventoryBatch saveAndFlush(InventoryBatch batch);

    Optional<InventoryBatch> findByIdAndOrganizationId(Long id, Long organizationId);

    boolean existsByOrganizationId(Long organizationId);

    /**
     * Step (a) of an allocation (ADR-064): IDs of the batches that look sellable, <b>without locking</b>, ascending.
     * The caller then locks them by primary key in this order and re-validates each one. A batch received after this
     * read is skipped by this allocation (correct, only slightly sub-optimal).
     */
    @Query("select b.id from InventoryBatch b where b.organizationId = :organizationId and b.branchId = :branchId"
            + " and b.variantId in :variantIds and b.status = com.bakeflow.inventory.domain.BatchStatus.ACTIVE"
            + " and b.available > 0 and b.expiresAt > :limit order by b.id")
    List<Long> findCandidateIds(
            @Param("organizationId") Long organizationId,
            @Param("branchId") Long branchId,
            @Param("variantIds") Collection<Long> variantIds,
            @Param("limit") Instant limit);

    /**
     * One batch locked {@code FOR UPDATE} through the <b>primary key only</b> (ADR-064). Every path that changes
     * quantities locks batches with this method, in ascending ID order. A condition on {@code organization_id} in SQL
     * could make MySQL lock through the unique {@code (organization_id, id)} index, whose entries ledger inserts read
     * with a shared foreign-key lock (a deadlock found by RandomisedInventoryIT); the organization is checked after
     * locking instead.
     */
    default Optional<InventoryBatch> lockById(Long organizationId, Long id) {
        return lockByPrimaryKey(id).filter(b -> b.getOrganizationId().equals(organizationId));
    }

    /**
     * {@code SELECT … WHERE id = ? FOR UPDATE}: an equality on the primary key locks only the clustered row. Use
     * {@link #lockById}, which also checks the organization (ADR-049).
     */
    @Query(value = "SELECT * FROM inventory_batch WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<InventoryBatch> lockByPrimaryKey(@Param("id") Long id);

    /** Units an allocation could take now, without locking (display only). */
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

    /** Expiry job (ADR-067, all organizations): IDs of ACTIVE batches past their expiry, ascending (no lock). */
    @Query("select b.id from InventoryBatch b where b.status = com.bakeflow.inventory.domain.BatchStatus.ACTIVE"
            + " and b.expiresAt <= :now order by b.id")
    List<Long> findDueForExpiryIds(@Param("now") Instant now, org.springframework.data.domain.Limit limit);

    /** Expiry job: one batch locked by primary key, any organization (system actor). */
    default Optional<InventoryBatch> lockForExpiryJob(Long id) {
        return lockByPrimaryKey(id);
    }

    /** Blocked batches with stock (alerts). */
    @Query("select b from InventoryBatch b where b.organizationId = :organizationId and b.branchId = :branchId"
            + " and b.status = com.bakeflow.inventory.domain.BatchStatus.BLOCKED order by b.expiresAt, b.id")
    List<InventoryBatch> findBlocked(@Param("organizationId") Long organizationId, @Param("branchId") Long branchId);
}
