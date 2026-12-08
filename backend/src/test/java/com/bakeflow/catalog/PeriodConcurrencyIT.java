package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.catalog.api.dto.GstRateRequest;
import com.bakeflow.catalog.application.TaxService;
import com.bakeflow.organization.TestOrganizations;
import com.bakeflow.shared.error.BakeFlowException;
import com.bakeflow.shared.time.BusinessTime;
import com.bakeflow.support.IntegrationTest;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * ADR-056: concurrent period changes for one parent are serialised by the parent row lock, so periods never
 * overlap; the same start twice succeeds once. Price and cost timelines are covered in slice 3.
 */
@IntegrationTest
class PeriodConcurrencyIT extends CatalogItSupport {

    private static final int ROUNDS = 5;

    @Autowired
    TaxService tax;

    @Autowired
    com.bakeflow.catalog.application.PricingService pricing;

    @Test
    void concurrentPriceAndCostChangesNeverOverlap() throws Exception {
        long orgId = TestOrganizations.create(organizations, settings, "Race Price Bakery")
                .getId();
        for (int round = 0; round < ROUNDS; round++) {
            long variant =
                    catalog.item(orgId, "Race price " + round, true).variant().getId();
            java.time.Instant start = java.time.Instant.now().plusSeconds(86_400);
            List<String> sameStart = race(
                    () -> pricing.schedulePrice(
                            orgAdminOf(orgId),
                            variant,
                            new com.bakeflow.catalog.api.dto.PriceRequest(new BigDecimal("110"), start)),
                    () -> pricing.schedulePrice(
                            orgAdminOf(orgId),
                            variant,
                            new com.bakeflow.catalog.api.dto.PriceRequest(new BigDecimal("120"), start)));
            assertThat(sameStart).containsExactlyInAnyOrder("OK", "CONFLICT");
            List<String> differentStarts = race(
                    () -> pricing.scheduleCost(
                            orgAdminOf(orgId),
                            variant,
                            new com.bakeflow.catalog.api.dto.CostRequest(new BigDecimal("30"), null)),
                    () -> pricing.scheduleCost(
                            orgAdminOf(orgId),
                            variant,
                            new com.bakeflow.catalog.api.dto.CostRequest(new BigDecimal("35"), start)));
            assertThat(differentStarts)
                    .as("a later start after an immediate one")
                    .contains("OK");
        }
        assertThat(overlaps("variant_price", "variant_id")).isEmpty();
        assertThat(overlaps("variant_cost", "variant_id")).isEmpty();
    }

    @Test
    void concurrentGstRateSchedulesNeverOverlap() throws Exception {
        long orgId = TestOrganizations.create(organizations, settings, "Race Tax Bakery")
                .getId();
        LocalDate today = LocalDate.now(BusinessTime.BUSINESS_ZONE);
        for (int round = 0; round < ROUNDS; round++) {
            long hsn = catalog.item(orgId, "Race " + round, true).hsnCode().getId();
            List<String> outcomes = race(
                    () -> tax.scheduleRate(
                            orgAdminOf(orgId), hsn, new GstRateRequest(new BigDecimal("12"), today.plusDays(10))),
                    () -> tax.scheduleRate(
                            orgAdminOf(orgId), hsn, new GstRateRequest(new BigDecimal("18"), today.plusDays(10))));
            assertThat(outcomes).as("same start date twice").containsExactlyInAnyOrder("OK", "CONFLICT");

            race(
                    () -> tax.scheduleRate(
                            orgAdminOf(orgId), hsn, new GstRateRequest(new BigDecimal("5"), today.plusDays(20))),
                    () -> tax.scheduleRate(
                            orgAdminOf(orgId), hsn, new GstRateRequest(new BigDecimal("28"), today.plusDays(30))));
        }
        assertThat(overlaps("gst_rate", "hsn_code_id")).isEmpty();
        Integer openEnded = jdbc.queryForObject(
                "SELECT MAX(c) FROM (SELECT COUNT(*) c FROM gst_rate WHERE organization_id = ? AND effective_to IS NULL"
                        + " GROUP BY hsn_code_id) t",
                Integer.class,
                orgId);
        assertThat(openEnded).as("exactly one open period per HSN code").isEqualTo(1);
    }

    /** Runs the calls at the same moment; returns OK or CONFLICT per call. */
    @SafeVarargs
    static List<String> race(Callable<?>... calls) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(calls.length);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<String>> futures = new ArrayList<>();
            for (Callable<?> call : calls) {
                futures.add(pool.submit(() -> {
                    start.await();
                    try {
                        call.call();
                        return "OK";
                    } catch (BakeFlowException | DataIntegrityViolationException e) {
                        return "CONFLICT";
                    }
                }));
            }
            start.countDown();
            List<String> outcomes = new ArrayList<>();
            for (Future<String> future : futures) {
                outcomes.add(future.get(30, TimeUnit.SECONDS));
            }
            return outcomes;
        } finally {
            pool.shutdownNow();
        }
    }
}
