package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.AdjustmentStatus;
import com.bakeflow.inventory.domain.StockAdjustment;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Stock adjustments, scoped by organization and branch (ADR-049, ADR-066). */
public interface StockAdjustmentRepository extends Repository<StockAdjustment, Long> {

    StockAdjustment save(StockAdjustment adjustment);

    StockAdjustment saveAndFlush(StockAdjustment adjustment);

    /**
     * The adjustment locked {@code FOR UPDATE} through its primary key (organization and branch checked after
     * locking, like batches, ADR-064). Lock order: adjustment row first, then its batch.
     */
    default Optional<StockAdjustment> lockById(Long organizationId, Long branchId, Long id) {
        return lockByPrimaryKey(id)
                .filter(a -> a.getOrganizationId().equals(organizationId)
                        && a.getBranchId().equals(branchId));
    }

    @Query(value = "SELECT * FROM stock_adjustment WHERE id = :id FOR UPDATE", nativeQuery = true)
    Optional<StockAdjustment> lockByPrimaryKey(@Param("id") Long id);

    /** Branch adjustments, newest first; {@code requestedBy} limits to one requester (non-approvers). */
    @Query(
            value = "select a from StockAdjustment a where a.organizationId = :organizationId"
                    + " and a.branchId = :branchId and (:status is null or a.status = :status)"
                    + " and (:requestedBy is null or a.createdBy = :requestedBy) order by a.id desc",
            countQuery = "select count(a) from StockAdjustment a where a.organizationId = :organizationId"
                    + " and a.branchId = :branchId and (:status is null or a.status = :status)"
                    + " and (:requestedBy is null or a.createdBy = :requestedBy)")
    Page<StockAdjustment> search(
            @Param("organizationId") Long organizationId,
            @Param("branchId") Long branchId,
            @Param("status") @Nullable AdjustmentStatus status,
            @Param("requestedBy") @Nullable String requestedBy,
            Pageable pageable);

    /** Pending adjustments of a branch (alerts). */
    List<StockAdjustment> findAllByOrganizationIdAndBranchIdAndStatusOrderByIdDesc(
            Long organizationId, Long branchId, AdjustmentStatus status);

    /** Adjustment expiry job (all organizations, system actor): pending past their 48 h. */
    @Query("select a.id from StockAdjustment a where a.status = com.bakeflow.inventory.domain.AdjustmentStatus.PENDING"
            + " and a.expiresAt <= :now order by a.expiresAt, a.id")
    List<Long> findExpiredPendingIds(@Param("now") Instant now, Limit limit);

    /** For the expiry job: one adjustment, locked {@code FOR UPDATE}. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from StockAdjustment a where a.id = :id")
    Optional<StockAdjustment> lockForExpiryJob(@Param("id") Long id);
}
