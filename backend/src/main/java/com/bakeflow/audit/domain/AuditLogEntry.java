package com.bakeflow.audit.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import org.jspecify.annotations.Nullable;

/**
 * One row of the append-only audit log. {@link Immutable}: Hibernate never issues UPDATEs for it, and there are no
 * setters. It does not extend {@code BaseEntity} because append-only tables have no {@code updated_*}/{@code version}
 * columns (coding conventions §4.2).
 */
@Entity
@Immutable
@Table(name = "audit_log")
public class AuditLogEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private @Nullable Long id;

    @Column(name = "organization_id")
    private @Nullable Long organizationId;

    @Column(name = "branch_id")
    private @Nullable Long branchId;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    @Column(name = "entity_type", nullable = false, length = 60)
    private String entityType;

    @Column(name = "entity_id", length = 64)
    private @Nullable String entityId;

    @Column(name = "summary", length = 500)
    private @Nullable String summary;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "before_state")
    private @Nullable String beforeState;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "after_state")
    private @Nullable String afterState;

    @Column(name = "correlation_id", length = 64)
    private @Nullable String correlationId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false, updatable = false, length = 64)
    private String createdBy;

    @Column(name = "actor_role", updatable = false, length = 30)
    private @Nullable String actorRole;

    protected AuditLogEntry() {
        // for JPA
    }

    @SuppressWarnings("java:S107") // one argument per column; created only by AuditService
    public AuditLogEntry(
            @Nullable Long organizationId,
            @Nullable Long branchId,
            String action,
            String entityType,
            @Nullable String entityId,
            @Nullable String summary,
            @Nullable String beforeState,
            @Nullable String afterState,
            @Nullable String correlationId,
            Instant createdAt,
            String createdBy,
            @Nullable String actorRole) {
        this.organizationId = organizationId;
        this.branchId = branchId;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.summary = summary;
        this.beforeState = beforeState;
        this.afterState = afterState;
        this.correlationId = correlationId;
        this.createdAt = createdAt;
        this.createdBy = createdBy;
        this.actorRole = actorRole;
    }

    public @Nullable Long getId() {
        return id;
    }

    public @Nullable Long getOrganizationId() {
        return organizationId;
    }

    public @Nullable Long getBranchId() {
        return branchId;
    }

    public String getAction() {
        return action;
    }

    public String getEntityType() {
        return entityType;
    }

    public @Nullable String getEntityId() {
        return entityId;
    }

    public @Nullable String getSummary() {
        return summary;
    }

    public @Nullable String getBeforeState() {
        return beforeState;
    }

    public @Nullable String getAfterState() {
        return afterState;
    }

    public @Nullable String getCorrelationId() {
        return correlationId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getCreatedBy() {
        return createdBy;
    }

    public @Nullable String getActorRole() {
        return actorRole;
    }
}
