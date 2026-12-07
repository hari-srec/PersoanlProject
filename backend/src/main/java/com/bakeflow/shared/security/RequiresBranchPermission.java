package com.bakeflow.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Branch-scoped <b>read</b> (ADR-048): the caller must hold the permission <b>and</b> may read the branch in the
 * {@code {branchId}} URI variable. ORG_ADMIN may read inactive branches of its organization; branch roles only
 * assigned, active branches. Another organization's branch is {@code 404}, an unassigned branch {@code 403}.
 *
 * <p>Enforced first by {@link AccessRuleInterceptor} (before the body is read or validated, TD-21), then again by
 * method security (second layer, bean {@code branchAccess}). The method needs a {@code @PathVariable long branchId}
 * (ArchUnit rule).
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}') and @branchAccess.canRead(#branchId)")
public @interface RequiresBranchPermission {

    /** Permission code, for example {@code ORGANIZATION_BRANCH_VIEW}. */
    String value();
}
