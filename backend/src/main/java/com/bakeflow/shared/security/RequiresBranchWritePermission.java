package com.bakeflow.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * Branch-scoped <b>write</b> (ADR-048): as {@link RequiresBranchPermission}, and the branch must be active
 * ({@code 409 ORGANIZATION_BRANCH_INACTIVE} otherwise). Required on every {@code POST}/{@code PUT}/{@code PATCH}/
 * {@code DELETE} with a {@code branchId}, except the few marked {@link InactiveBranchAllowed}.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}') and @branchAccess.canWrite(#branchId)")
public @interface RequiresBranchWritePermission {

    /** Permission code, for example {@code ORGANIZATION_BRANCH_MANAGE}. */
    String value();
}
