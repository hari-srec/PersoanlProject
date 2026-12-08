package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.MovementKind;
import com.bakeflow.inventory.domain.StockMovement;
import java.time.Instant;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/**
 * Append-only access to the stock movement ledger (ADR-063, NFR-30): it extends the bare {@link Repository} and
 * declares only {@code save} and reads. ArchUnit fails the build on any update or delete path.
 */
public interface StockMovementRepository extends Repository<StockMovement, Long> {

    StockMovement save(StockMovement movement);

    List<StockMovement> findAllByOrganizationIdAndBatchIdOrderByIdAsc(Long organizationId, Long batchId);

    /** Movement history of a branch with optional filters, newest first ({@code to} is exclusive). */
    @Query(
            value = "select m from StockMovement m where m.organizationId = :organizationId"
                    + " and m.branchId = :branchId"
                    + " and (:variantId is null or m.variantId = :variantId)"
                    + " and (:batchId is null or m.batchId = :batchId)"
                    + " and (:type is null or m.type = :type)"
                    + " and (:from is null or m.createdAt >= :from)"
                    + " and (:to is null or m.createdAt < :to)"
                    + " order by m.id desc",
            countQuery = "select count(m) from StockMovement m where m.organizationId = :organizationId"
                    + " and m.branchId = :branchId"
                    + " and (:variantId is null or m.variantId = :variantId)"
                    + " and (:batchId is null or m.batchId = :batchId)"
                    + " and (:type is null or m.type = :type)"
                    + " and (:from is null or m.createdAt >= :from)"
                    + " and (:to is null or m.createdAt < :to)")
    Page<StockMovement> search(
            @Param("organizationId") Long organizationId,
            @Param("branchId") Long branchId,
            @Param("variantId") @Nullable Long variantId,
            @Param("batchId") @Nullable Long batchId,
            @Param("type") @Nullable MovementKind type,
            @Param("from") @Nullable Instant from,
            @Param("to") @Nullable Instant to,
            Pageable pageable);
}
