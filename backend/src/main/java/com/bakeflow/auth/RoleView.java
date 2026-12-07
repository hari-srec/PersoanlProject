package com.bakeflow.auth;

/**
 * A staff role as other modules see it. {@code rank} is {@code role.display_order}: 1 = SUPER_ADMIN (highest) …
 * 4 = BRANCH_STAFF (ADR-047). {@code scope} is {@code SYSTEM}, {@code ORGANIZATION} or {@code BRANCH}.
 */
public record RoleView(String code, String name, String scope, int rank) {}
