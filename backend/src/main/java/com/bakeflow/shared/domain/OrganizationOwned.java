package com.bakeflow.shared.domain;

/**
 * Marker for entities that belong to exactly one organization (ADR-049). Their repositories must not expose unscoped
 * look-ups ({@code findById}, {@code findAll}, {@code existsById}, {@code deleteById}, …); every query takes the
 * organization ID. Enforced by an ArchUnit rule. Lives in {@code shared} because entities of every business module
 * implement it.
 */
public interface OrganizationOwned {

    /** The owning organization; never changes after creation. */
    Long getOrganizationId();
}
