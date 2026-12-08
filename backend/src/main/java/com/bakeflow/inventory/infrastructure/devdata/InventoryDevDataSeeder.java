package com.bakeflow.inventory.infrastructure.devdata;

import com.bakeflow.catalog.CatalogApi;
import com.bakeflow.catalog.VariantInfo;
import com.bakeflow.inventory.AllocationPurpose;
import com.bakeflow.inventory.AllocationRequest;
import com.bakeflow.inventory.InsufficientStockException;
import com.bakeflow.inventory.InventoryApi;
import com.bakeflow.inventory.StockReference;
import com.bakeflow.inventory.application.StockReceiptService;
import com.bakeflow.organization.OrganizationDirectoryApi;
import com.bakeflow.organization.OrganizationDirectoryApi.BranchRef;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * <b>{@code dev} profile only</b> (ADR-052): stock for the three branches of Chennai Delights Bakery so FEFO and
 * expiry are visible in the browser. Per variant switched on at a branch: a fresh batch, and in turn a batch expiring
 * within a few hours (inside the 2 h online cut-off for some) and an already expired one (status still ACTIVE, as if
 * the 3.6 job had not run yet). Then a few counter sales through {@link InventoryApi}, so the movement history has
 * FEFO sales in it. Runs after the catalog seeder; idempotent (does nothing when the organization has any batch).
 */
@Component
@Profile("dev")
@Order(Ordered.LOWEST_PRECEDENCE)
class InventoryDevDataSeeder implements ApplicationRunner {

    static final String ORGANIZATION = "Chennai Delights Bakery";

    private static final Logger log = LoggerFactory.getLogger(InventoryDevDataSeeder.class);

    private final OrganizationDirectoryApi directory;
    private final CatalogApi catalog;
    private final StockReceiptService receipts;
    private final InventoryApi inventory;
    private final Clock clock;

    InventoryDevDataSeeder(
            OrganizationDirectoryApi directory,
            CatalogApi catalog,
            StockReceiptService receipts,
            InventoryApi inventory,
            Clock clock) {
        this.directory = directory;
        this.catalog = catalog;
        this.receipts = receipts;
        this.inventory = inventory;
        this.clock = clock;
    }

    @Override
    public void run(ApplicationArguments args) {
        var organization = directory.findByDisplayName(ORGANIZATION).orElse(null);
        if (organization == null || receipts.hasStock(organization.id())) {
            return;
        }
        long org = organization.id();
        Instant now = clock.instant();
        int batchCount = 0;
        int sales = 0;
        for (BranchRef branch : directory.branchesOf(org)) {
            if (!branch.active()) {
                continue;
            }
            List<Long> variantIds = catalog.availableVariantIds(org, branch.id());
            Map<Long, VariantInfo> infos = catalog.variantInfos(org, variantIds);
            for (int i = 0; i < variantIds.size(); i++) {
                long variantId = variantIds.get(i);
                int shelfLife = Math.max(6, infos.get(variantId).defaultShelfLifeHours());
                // fresh: baked or delivered this morning
                Instant made = now.minus(2, ChronoUnit.HOURS);
                receipts.seedBatch(
                        org, branch.id(), variantId, 8 + (i * 7) % 13, made, made.plus(shelfLife, ChronoUnit.HOURS));
                batchCount++;
                if (i % 3 == 0) {
                    // expiring soon: 1 h (inside the online cut-off) or 4 h
                    Instant expires = now.plus(i % 2 == 0 ? 1 : 4, ChronoUnit.HOURS);
                    receipts.seedBatch(
                            org, branch.id(), variantId, 4, expires.minus(shelfLife, ChronoUnit.HOURS), expires);
                    batchCount++;
                }
                if (i % 4 == 1) {
                    // already expired, not yet written off (3.6)
                    Instant expired = now.minus(2, ChronoUnit.HOURS);
                    receipts.seedBatch(
                            org, branch.id(), variantId, 3, expired.minus(shelfLife, ChronoUnit.HOURS), expired);
                    batchCount++;
                }
            }
            for (int i = 0; i < Math.min(3, variantIds.size()); i++) {
                try {
                    inventory.allocate(new AllocationRequest(
                            org,
                            branch.id(),
                            AllocationPurpose.COUNTER,
                            new StockReference("DEV_SALE", branch.code() + "-" + (i + 1)),
                            List.of(new AllocationRequest.Line(variantIds.get(i * 3 % variantIds.size()), 5))));
                    sales++;
                } catch (InsufficientStockException e) {
                    // not enough sellable stock for this sample sale: skip it
                }
            }
        }
        log.info(
                "Dev inventory created: {} batches (fresh, expiring soon, expired) and {} counter sales",
                batchCount,
                sales);
    }
}
