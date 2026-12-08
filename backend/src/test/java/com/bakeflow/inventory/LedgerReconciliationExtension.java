package com.bakeflow.inventory;

import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.junit.jupiter.SpringExtension;

/** Runs {@link LedgerReconciliation#assertBalanced} after every test of an {@link InventoryIntegrationTest} class. */
public class LedgerReconciliationExtension implements AfterEachCallback {

    @Override
    public void afterEach(ExtensionContext context) {
        JdbcTemplate jdbc = SpringExtension.getApplicationContext(context).getBean(JdbcTemplate.class);
        LedgerReconciliation.assertBalanced(jdbc);
    }
}
