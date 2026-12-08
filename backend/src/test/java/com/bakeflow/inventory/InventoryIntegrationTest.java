package com.bakeflow.inventory;

import com.bakeflow.support.IntegrationTest;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.junit.jupiter.api.extension.ExtendWith;

/**
 * {@link IntegrationTest} plus the ledger reconciliation after every test (owner requirement, ADR-063). Every
 * inventory integration test uses it; the application context is the same cached one.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@IntegrationTest
@ExtendWith(LedgerReconciliationExtension.class)
public @interface InventoryIntegrationTest {}
