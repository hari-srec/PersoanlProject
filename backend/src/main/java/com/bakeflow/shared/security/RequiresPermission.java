package com.bakeflow.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.security.access.prepost.PreAuthorize;

/**
 * The caller must hold the given permission (ADR-042). Put it on controller methods; the value is a permission code
 * constant from the owning module's {@code <Module>Permissions} class, for example
 * {@code @RequiresPermission(AuthPermissions.AUTH_PASSWORD_CHANGE_OWN)}.
 *
 * <p>Organization and branch scope are checked separately in application services (BR-14).
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
@PreAuthorize("hasAuthority('{value}')")
public @interface RequiresPermission {

    /** Permission code, for example {@code INVENTORY_ADJUSTMENT_APPROVE}. */
    String value();
}
