package com.bakeflow.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Documents that this endpoint is reachable without an access token (ADR-042). It grants nothing by itself: the URL
 * must also be listed as public in the security filter chain. Every controller method carries exactly one of
 * {@code @PublicEndpoint}, {@link AuthenticatedOnly} or {@link RequiresPermission} (checked by ArchitectureTest).
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface PublicEndpoint {}
