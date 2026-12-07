package com.bakeflow.shared.security;

/**
 * Supplies whoever is performing the current operation. Used by JPA auditing ({@code created_by}/{@code updated_by})
 * and by the audit module ({@code created_by}, {@code actor_role}), so both always agree.
 */
public interface CurrentActorProvider {

    /** The current actor, for example {@link CurrentActor#SYSTEM} or {@code STAFF:12} with its role. */
    CurrentActor currentActor();
}
