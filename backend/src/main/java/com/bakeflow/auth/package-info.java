/**
 * Staff authentication and authorization (module 3.1): staff accounts, roles and permissions, login, tokens and
 * sessions. The root package is the published interface (permission constants; later {@code StaffAccountApi} and
 * the authenticated principal); sub-packages are internal.
 */
@ApplicationModule(displayName = "Auth")
@NullMarked
package com.bakeflow.auth;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
