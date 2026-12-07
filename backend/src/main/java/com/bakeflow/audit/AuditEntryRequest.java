package com.bakeflow.audit;

import com.bakeflow.shared.security.CurrentActor;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

/**
 * What happened, to which entity, and (optionally) in which organization/branch, with before/after snapshots.
 *
 * <ul>
 *   <li>{@code action}: UPPER_SNAKE_CASE verb phrase, max 60 characters, for example {@code STOCK_ADJUSTMENT_APPROVED}.
 *   <li>{@code entityType}: UPPER_SNAKE_CASE, max 60 characters, for example {@code STOCK_ADJUSTMENT}.
 *   <li>{@code beforeState}/{@code afterState}: any object that serialises to JSON (typically a small record), or
 *       {@code null}. <b>Audit snapshots must never contain passwords, password hashes, tokens, OTPs, or full
 *       card/UPI payment details. Snapshot only the fields needed to explain the change.</b>
 *   <li>{@code actor}: normally {@code null}, meaning "whoever is signed in" ({@code CurrentActorProvider}). Set it
 *       with {@link #withActor} only when the actor is known but not yet signed in, for example during login
 *       (ADR-043).
 * </ul>
 */
public record AuditEntryRequest(
        String action,
        String entityType,
        @Nullable String entityId,
        @Nullable Long organizationId,
        @Nullable Long branchId,
        @Nullable String summary,
        @Nullable Object beforeState,
        @Nullable Object afterState,
        @Nullable CurrentActor actor) {

    private static final Pattern CODE = Pattern.compile("^[A-Z][A-Z0-9_]{0,59}$");
    private static final int MAX_ENTITY_ID = 64;
    private static final int MAX_SUMMARY = 500;

    public AuditEntryRequest {
        requireCode(action, "action");
        requireCode(entityType, "entityType");
        if (entityId != null && entityId.length() > MAX_ENTITY_ID) {
            throw new IllegalArgumentException("entityId must be at most " + MAX_ENTITY_ID + " characters");
        }
        if (summary != null && summary.length() > MAX_SUMMARY) {
            throw new IllegalArgumentException("summary must be at most " + MAX_SUMMARY + " characters");
        }
    }

    /** Starts an entry for an entity with the given id (may be {@code null} for actions without one entity). */
    public static AuditEntryRequest of(String action, String entityType, @Nullable Object entityId) {
        return new AuditEntryRequest(
                action, entityType, entityId == null ? null : entityId.toString(), null, null, null, null, null, null);
    }

    /** Organization and branch the change belongs to (either may be {@code null}). */
    public AuditEntryRequest withScope(@Nullable Long organizationId, @Nullable Long branchId) {
        return new AuditEntryRequest(
                action, entityType, entityId, organizationId, branchId, summary, beforeState, afterState, actor);
    }

    /** Snapshots before and after the change (either may be {@code null}, for example on create or delete). */
    public AuditEntryRequest withChange(@Nullable Object before, @Nullable Object after) {
        return new AuditEntryRequest(
                action, entityType, entityId, organizationId, branchId, summary, before, after, actor);
    }

    /** A short human-readable description, max 500 characters. */
    public AuditEntryRequest withSummary(String text) {
        return new AuditEntryRequest(
                action, entityType, entityId, organizationId, branchId, text, beforeState, afterState, actor);
    }

    /**
     * Overrides the actor for this entry. Only for authentication events, where the actor is known but not signed in
     * yet (successful login) or unknown ({@link CurrentActor#ANONYMOUS}, failed login).
     */
    public AuditEntryRequest withActor(CurrentActor explicitActor) {
        return new AuditEntryRequest(
                action,
                entityType,
                entityId,
                organizationId,
                branchId,
                summary,
                beforeState,
                afterState,
                Objects.requireNonNull(explicitActor, "explicitActor"));
    }

    private static void requireCode(String value, String name) {
        Objects.requireNonNull(value, name);
        if (!CODE.matcher(value).matches()) {
            throw new IllegalArgumentException(name + " must be UPPER_SNAKE_CASE (max 60 characters): " + value);
        }
    }
}
