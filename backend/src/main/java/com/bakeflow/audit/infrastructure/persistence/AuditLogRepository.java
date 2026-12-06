package com.bakeflow.audit.infrastructure.persistence;

import com.bakeflow.audit.domain.AuditLogEntry;
import java.util.List;
import java.util.Optional;
import org.springframework.data.repository.Repository;

/**
 * Append-only access to {@code audit_log}: it extends the bare {@link Repository}, so no update or delete methods
 * exist at all (NFR-30).
 */
public interface AuditLogRepository extends Repository<AuditLogEntry, Long> {

    AuditLogEntry save(AuditLogEntry entry);

    Optional<AuditLogEntry> findById(Long id);

    List<AuditLogEntry> findByEntityTypeAndEntityIdOrderByIdAsc(String entityType, String entityId);

    long count();
}
