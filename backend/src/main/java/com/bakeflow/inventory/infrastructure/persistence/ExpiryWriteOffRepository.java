package com.bakeflow.inventory.infrastructure.persistence;

import com.bakeflow.inventory.domain.ExpiryWriteOff;
import java.util.List;
import org.springframework.data.repository.Repository;

/** Insert-only expiry write-offs (ADR-067); no update or delete paths (ArchUnit). */
public interface ExpiryWriteOffRepository extends Repository<ExpiryWriteOff, Long> {

    ExpiryWriteOff save(ExpiryWriteOff writeOff);

    List<ExpiryWriteOff> findAllByOrganizationIdAndBatchIdOrderByIdAsc(Long organizationId, Long batchId);
}
