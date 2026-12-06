package com.bakeflow.shared.security;

/**
 * Supplies the actor key of whoever is performing the current operation. Used by JPA auditing
 * ({@code created_by}/{@code updated_by}) and by the audit module, so both always agree.
 */
public interface CurrentActorProvider {

    /** The current actor key, for example {@code SYSTEM} or {@code STAFF:12}. Never {@code null}. */
    String currentActor();
}
