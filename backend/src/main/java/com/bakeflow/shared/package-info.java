/**
 * Shared building blocks used by every module: base entity, error handling, correlation IDs,
 * temporary security configuration, Jackson/OpenAPI configuration, money and time helpers.
 *
 * <p>Declared as an <b>open</b> module (ADR-020): other modules may use any of its types. Keep it free of
 * business logic.
 */
@ApplicationModule(displayName = "Shared", type = ApplicationModule.Type.OPEN)
@NullMarked
package com.bakeflow.shared;

import org.jspecify.annotations.NullMarked;
import org.springframework.modulith.ApplicationModule;
