package com.bakeflow.audit.application;

import com.bakeflow.audit.AuditEntryRequest;
import com.bakeflow.audit.AuditRecorder;
import com.bakeflow.audit.domain.AuditLogEntry;
import com.bakeflow.audit.infrastructure.persistence.AuditLogRepository;
import com.bakeflow.shared.security.CurrentActor;
import com.bakeflow.shared.security.CurrentActorProvider;
import com.bakeflow.shared.web.CorrelationId;
import java.time.Clock;
import java.time.Instant;
import org.jspecify.annotations.Nullable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/**
 * Implements {@link AuditRecorder}.
 *
 * <p>{@link Propagation#MANDATORY}: joins the caller's transaction and refuses to run without one. This guarantees
 * the audit row commits or rolls back together with the business change it describes (BR-15).
 */
@Service
public class AuditService implements AuditRecorder {

    private final AuditLogRepository repository;
    private final CurrentActorProvider actorProvider;
    private final JsonMapper jsonMapper;
    private final Clock clock;

    public AuditService(
            AuditLogRepository repository, CurrentActorProvider actorProvider, JsonMapper jsonMapper, Clock clock) {
        this.repository = repository;
        this.actorProvider = actorProvider;
        this.jsonMapper = jsonMapper;
        this.clock = clock;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(AuditEntryRequest entry) {
        CurrentActor actor = entry.actor() != null ? entry.actor() : actorProvider.currentActor();
        repository.save(new AuditLogEntry(
                entry.organizationId(),
                entry.branchId(),
                entry.action(),
                entry.entityType(),
                entry.entityId(),
                entry.summary(),
                toJson(entry.beforeState()),
                toJson(entry.afterState()),
                CorrelationId.current(),
                Instant.now(clock),
                actor.key(),
                actor.role()));
    }

    private @Nullable String toJson(@Nullable Object state) {
        return state == null ? null : jsonMapper.writeValueAsString(state);
    }
}
