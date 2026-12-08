package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.StockAllocation;
import jakarta.persistence.LockModeType;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Allocations and reservations, scoped by organization; the header insert is idempotent (ADR-065). */
public interface StockAllocationRepository extends Repository<StockAllocation, Long> {

    StockAllocation save(StockAllocation allocation);

    /**
     * Inserts the allocation header unless the reference exists. A concurrent insert of the same reference waits for
     * the first transaction and then affects 0 rows. Returns the number of inserted rows (0 or 1). The caller
     * validates every column first, because {@code INSERT IGNORE} also turns other errors into "0 rows".
     */
    @Modifying(flushAutomatically = true)
    @Query(
            value = "INSERT IGNORE INTO stock_allocation (organization_id, branch_id, purpose, reference_type,"
                    + " reference_id, request_hash, total_quantity, status, expires_at, created_at, created_by,"
                    + " updated_at, updated_by, version) VALUES (:organizationId, :branchId, :purpose,"
                    + " :referenceType, :referenceId, :requestHash, :totalQuantity, :status, :expiresAt, :now,"
                    + " :actor, :now, :actor, 0)",
            nativeQuery = true)
    int insertIfAbsent(
            @Param("organizationId") long organizationId,
            @Param("branchId") long branchId,
            @Param("purpose") String purpose,
            @Param("referenceType") String referenceType,
            @Param("referenceId") String referenceId,
            @Param("requestHash") String requestHash,
            @Param("totalQuantity") int totalQuantity,
            @Param("status") String status,
            @Param("expiresAt") @Nullable Instant expiresAt,
            @Param("now") Instant now,
            @Param("actor") String actor);

    /**
     * Plain read (no lock): the replay shortcut at the start of an allocation. A missed row (older snapshot) is caught
     * by the idempotent header insert later.
     */
    Optional<StockAllocation> findByOrganizationIdAndReferenceTypeAndReferenceId(
            Long organizationId, String referenceType, String referenceId);

    /** Locking read ({@code FOR UPDATE}) for state changes (release, consume, extend) and the new-allocation path. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from StockAllocation a where a.organizationId = :organizationId"
            + " and a.referenceType = :referenceType and a.referenceId = :referenceId")
    Optional<StockAllocation> lockByReference(
            @Param("organizationId") Long organizationId,
            @Param("referenceType") String referenceType,
            @Param("referenceId") String referenceId);

    /**
     * Shared locking read ({@code FOR SHARE}): sees the latest committed row even inside an older snapshot, and
     * several replays of the same reference can hold it together (no lock-upgrade deadlock).
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select a from StockAllocation a where a.organizationId = :organizationId"
            + " and a.referenceType = :referenceType and a.referenceId = :referenceId")
    Optional<StockAllocation> findByReferenceForShare(
            @Param("organizationId") Long organizationId,
            @Param("referenceType") String referenceType,
            @Param("referenceId") String referenceId);

    /** Reservation expiry job (all organizations, system actor): reservations whose expiry has passed. */
    @Query("select a.id from StockAllocation a where a.status = com.bakeflow.inventory.AllocationStatus.RESERVED"
            + " and a.expiresAt <= :now order by a.expiresAt, a.id")
    List<Long> findExpiredReservationIds(@Param("now") Instant now, Limit limit);

    /** For the expiry job: the reservation with its organization, locked {@code FOR UPDATE}. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from StockAllocation a where a.id = :id")
    Optional<StockAllocation> lockForExpiryJob(@Param("id") Long id);
}
