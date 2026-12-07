package com.bakeflow.shared.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * Marks a writing endpoint that must also work on an <b>inactive</b> branch, so it uses
 * {@link RequiresBranchPermission} instead of {@link RequiresBranchWritePermission}. The only use in 3.2 is
 * "reactivate branch". ArchUnit allows it only on write mappings together with {@code @RequiresBranchPermission}.
 */
@Documented
@Target(ElementType.METHOD)
@Retention(RetentionPolicy.RUNTIME)
public @interface InactiveBranchAllowed {}
