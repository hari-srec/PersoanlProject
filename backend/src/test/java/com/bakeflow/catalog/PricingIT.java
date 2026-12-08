package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.shared.time.BusinessTime;
import com.bakeflow.support.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Prices, costs and point-in-time lookups (catalog-api.md §6 and §9, ADR-056, ADR-057). */
@IntegrationTest
class PricingIT extends CatalogItSupport {

    @Autowired
    CatalogApi catalogApi;

    OrganizationApi api;
    BranchWorld world;
    String admin;
    TestCatalog.Item item;
    String prices;
    String costs;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Pricing Bakery");
        admin = api.accessTokenOf(world.admin);
        item = catalog.item(world.organizationId, "Priced", true); // 100.00 since 2026-01-01
        prices = "/api/v1/variants/" + item.variant().getId() + "/prices";
        costs = "/api/v1/variants/" + item.variant().getId() + "/costs";
    }

    private static Map<String, Object> amount(String amount, Instant from) {
        Map<String, Object> body = new HashMap<>();
        body.put("amount", amount);
        body.put("effectiveFrom", from == null ? null : from.toString());
        return body;
    }

    @Test
    void immediateAndScheduledPricesFormOneTimeline() throws Exception {
        MvcResult now = api.call(HttpMethod.POST, prices, admin, amount("179.50", null));
        assertThat(now.getResponse().getStatus())
                .as(now.getResponse().getContentAsString())
                .isEqualTo(201);
        assertThat(api.body(now).get("amount").asString()).isEqualTo("179.50");
        assertThat(api.body(now).get("status").asString()).isEqualTo("CURRENT");

        Instant later = Instant.now().plus(10, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        MvcResult scheduled = api.call(HttpMethod.POST, prices, admin, amount("199.00", later));
        assertThat(api.body(scheduled).get("status").asString()).isEqualTo("SCHEDULED");

        JsonNode history = api.body(api.call(HttpMethod.GET, prices, admin, null));
        assertThat(history.valueStream().map(p -> p.get("status").asString()))
                .containsExactly("SCHEDULED", "CURRENT", "PAST");
        assertThat(history.at("/1/effectiveTo").asString()).isEqualTo(later.toString());
        JsonNode variant = api.body(
                api.call(HttpMethod.GET, "/api/v1/variants/" + item.variant().getId(), admin, null));
        assertThat(variant.at("/currentPrice/amount").asString()).isEqualTo("179.50");
        assertThat(variant.at("/nextPrice/amount").asString()).isEqualTo("199.00");
        assertThat(overlaps("variant_price", "variant_id")).isEmpty();
        assertThat(api.auditRows("VARIANT_PRICE", api.body(scheduled).get("id").asLong())
                        .getFirst())
                .containsEntry("action", "VARIANT_PRICE_SCHEDULED");
    }

    @Test
    void backDatingConflictsAndCancellation() throws Exception {
        MvcResult past = api.call(
                HttpMethod.POST, prices, admin, amount("120.00", Instant.now().minusSeconds(3600)));
        assertThat(past.getResponse().getStatus()).isEqualTo(422);
        assertThat(api.body(past).get("code").asString()).isEqualTo("CATALOG_EFFECTIVE_DATE_IN_PAST");
        assertThat(api.call(HttpMethod.POST, prices, admin, amount("0", null))
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);
        assertThat(api.call(HttpMethod.POST, prices, admin, amount("10.123", null))
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);

        Instant later = Instant.now().plus(5, ChronoUnit.DAYS);
        long scheduledId = api.body(api.call(HttpMethod.POST, prices, admin, amount("150.00", later)))
                .get("id")
                .asLong();
        MvcResult earlier = api.call(HttpMethod.POST, prices, admin, amount("140.00", later.minusSeconds(60)));
        assertThat(api.body(earlier).get("code").asString()).isEqualTo("CATALOG_PERIOD_CONFLICT");

        JsonNode history = api.body(api.call(HttpMethod.GET, prices, admin, null));
        long currentId = history.at("/1/id").asLong();
        MvcResult cancelCurrent = api.call(HttpMethod.DELETE, prices + "/" + currentId, admin, null);
        assertThat(api.body(cancelCurrent).get("code").asString()).isEqualTo("CATALOG_PERIOD_NOT_CANCELLABLE");
        assertThat(api.call(HttpMethod.DELETE, prices + "/" + scheduledId, admin, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(204);
        JsonNode after = api.body(api.call(HttpMethod.GET, prices, admin, null));
        assertThat(after).hasSize(1);
        assertThat(after.at("/0/effectiveTo").isNull()).isTrue();
    }

    @Test
    void costsAreConfidentialAndFollowTheSameRules() throws Exception {
        MvcResult created = api.call(HttpMethod.POST, costs, admin, amount("0.00", null));
        assertThat(created.getResponse().getStatus()).as("zero cost allowed").isEqualTo(201);
        assertThat(api.call(HttpMethod.POST, costs, admin, amount("-1", null))
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);
        assertThat(api.body(api.call(HttpMethod.GET, costs, admin, null))).hasSize(1);

        for (String token : new String[] {api.accessTokenOf(world.tngManager), api.accessTokenOf(world.tngStaff)}) {
            assertThat(api.call(HttpMethod.GET, costs, token, null)
                            .getResponse()
                            .getStatus())
                    .isEqualTo(403);
            assertThat(api.call(HttpMethod.POST, costs, token, amount("1", null))
                            .getResponse()
                            .getStatus())
                    .isEqualTo(403);
            assertThat(api.call(HttpMethod.POST, prices, token, amount("1", null))
                            .getResponse()
                            .getStatus())
                    .isEqualTo(403);
            assertThat(api.call(HttpMethod.GET, prices, token, null)
                            .getResponse()
                            .getStatus())
                    .as("prices are visible")
                    .isEqualTo(200);
        }
    }

    @Test
    void pointInTimeLookupBeforeAtAndAfterAChangeIncludingTheIstGstBoundary() throws Exception {
        Instant change = Instant.now().plus(3, ChronoUnit.DAYS).truncatedTo(ChronoUnit.SECONDS);
        api.call(HttpMethod.POST, prices, admin, amount("120.00", change));
        LocalDate gstDay = LocalDate.now(BusinessTime.BUSINESS_ZONE).plusDays(5);
        api.call(
                HttpMethod.POST,
                "/api/v1/hsn-codes/" + item.hsnCode().getId() + "/gst-rates",
                admin,
                Map.of("rate", "12.00", "effectiveFrom", gstDay.toString()));
        long org = world.organizationId;
        long variant = item.variant().getId();

        assertThat(catalogApi
                        .pricingAt(org, variant, change.minusNanos(1000))
                        .orElseThrow()
                        .unitPrice())
                .as("before")
                .isEqualByComparingTo("100.00");
        assertThat(catalogApi.pricingAt(org, variant, change).orElseThrow().unitPrice())
                .as("at")
                .isEqualByComparingTo("120.00");
        assertThat(catalogApi
                        .pricingAt(org, variant, change.plus(30, ChronoUnit.DAYS))
                        .orElseThrow()
                        .unitPrice())
                .as("after")
                .isEqualByComparingTo("120.00");

        Instant istMidnight = gstDay.atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant();
        assertThat(catalogApi
                        .pricingAt(org, variant, istMidnight.minusNanos(1000))
                        .orElseThrow()
                        .gstRate())
                .as("23:59:59 IST the day before")
                .isEqualByComparingTo("5.00");
        assertThat(catalogApi.pricingAt(org, variant, istMidnight).orElseThrow().gstRate())
                .as("00:00 IST")
                .isEqualByComparingTo("12.00");
        assertThat(catalogApi
                        .pricingAt(org, variant, Instant.parse("2025-06-01T00:00:00Z"))
                        .orElseThrow()
                        .billable())
                .as("no price or rate before the first periods")
                .isFalse();
        assertThat(catalogApi.pricingAt(org + 1_000_000, variant, change))
                .as("other organization")
                .isEmpty();

        assertThat(catalogApi.variantInfo(org, variant).orElseThrow().defaultShelfLifeHours())
                .isEqualTo(24);
        api.call(HttpMethod.POST, costs, admin, amount("37.21", null));
        assertThat(catalogApi
                        .standardCostAt(org, variant, Instant.now().plusSeconds(1))
                        .orElseThrow())
                .isEqualByComparingTo("37.21");
        assertThat(catalogApi.isSoldAt(org, world.tng.getId(), variant, SalesChannel.POS, Instant.now()))
                .as("no availability row yet")
                .isFalse();
    }
}
