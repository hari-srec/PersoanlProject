package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.catalog.application.TaxService;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.shared.time.BusinessTime;
import com.bakeflow.support.IntegrationTest;
import java.time.Instant;
import java.time.LocalDate;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** HSN codes and GST rate timelines (catalog-api.md §4, ADR-006, ADR-056). */
@IntegrationTest
class TaxIT extends CatalogItSupport {

    private static final String BASE = "/api/v1/hsn-codes";

    @Autowired
    TaxService taxService;

    OrganizationApi api;
    BranchWorld world;
    String admin;
    LocalDate today;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Tax Bakery");
        admin = api.accessTokenOf(world.admin);
        today = LocalDate.now(BusinessTime.BUSINESS_ZONE);
    }

    private JsonNode createHsn(String code, String rate) throws Exception {
        MvcResult result = api.call(
                HttpMethod.POST,
                BASE,
                admin,
                Map.of("code", code, "description", "Test code", "rate", rate, "effectiveFrom", today.toString()));
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        return api.body(result);
    }

    @Test
    void createsWithFirstRateAndRejectsDuplicatesAndPastDates() throws Exception {
        JsonNode hsn = createHsn("1905", "5.00");
        assertThat(hsn.at("/currentRate/rate").asString()).isEqualTo("5.00");
        assertThat(hsn.at("/currentRate/effectiveTo").isNull()).isTrue();
        assertThat(api.auditRows("HSN_CODE", hsn.get("id").asLong()).getFirst())
                .containsEntry("action", "HSN_CODE_CREATED");

        MvcResult duplicate = api.call(
                HttpMethod.POST,
                BASE,
                admin,
                Map.of("code", "1905", "description", "x", "rate", "5", "effectiveFrom", today.toString()));
        assertThat(api.body(duplicate).get("code").asString()).isEqualTo("CATALOG_HSN_CODE_TAKEN");
        MvcResult past = api.call(
                HttpMethod.POST,
                BASE,
                admin,
                Map.of(
                        "code",
                        "2106",
                        "description",
                        "x",
                        "rate",
                        "5",
                        "effectiveFrom",
                        today.minusDays(1).toString()));
        assertThat(past.getResponse().getStatus()).isEqualTo(422);
        assertThat(api.body(past).get("code").asString()).isEqualTo("CATALOG_EFFECTIVE_DATE_IN_PAST");
        MvcResult badCode = api.call(
                HttpMethod.POST,
                BASE,
                admin,
                Map.of("code", "19A5", "description", "x", "rate", "5", "effectiveFrom", today.toString()));
        assertThat(badCode.getResponse().getStatus()).isEqualTo(400);
        MvcResult codeChange = api.call(
                HttpMethod.PUT,
                BASE + "/" + hsn.get("id").asLong(),
                admin,
                Map.of("code", "2106", "description", "x", "version", 0));
        assertThat(api.body(codeChange).at("/errors/0/field").asString()).isEqualTo("code");
    }

    @Test
    void schedulingClosesThePreviousPeriodAndCancellingReopensIt() throws Exception {
        long id = createHsn("190590", "5.00").get("id").asLong();
        LocalDate april = today.plusDays(30);

        MvcResult scheduled = api.call(
                HttpMethod.POST,
                BASE + "/" + id + "/gst-rates",
                admin,
                Map.of("rate", "12.00", "effectiveFrom", april.toString()));
        assertThat(scheduled.getResponse().getStatus()).isEqualTo(201);
        JsonNode body = api.body(scheduled);
        assertThat(body.at("/rates/0/status").asString()).isEqualTo("SCHEDULED");
        assertThat(body.at("/rates/1/effectiveTo").asString()).isEqualTo(april.toString());
        assertThat(body.at("/currentRate/rate").asString()).isEqualTo("5.00");
        long scheduledId = body.at("/rates/0/id").asLong();
        long currentId = body.at("/rates/1/id").asLong();

        MvcResult notAfter = api.call(
                HttpMethod.POST,
                BASE + "/" + id + "/gst-rates",
                admin,
                Map.of("rate", "18.00", "effectiveFrom", april.minusDays(1).toString()));
        assertThat(api.body(notAfter).get("code").asString()).isEqualTo("CATALOG_PERIOD_CONFLICT");

        MvcResult cancelCurrent = api.call(HttpMethod.DELETE, BASE + "/" + id + "/gst-rates/" + currentId, admin, null);
        assertThat(api.body(cancelCurrent).get("code").asString()).isEqualTo("CATALOG_PERIOD_NOT_CANCELLABLE");

        assertThat(api.call(HttpMethod.DELETE, BASE + "/" + id + "/gst-rates/" + scheduledId, admin, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(204);
        JsonNode after = api.body(api.call(HttpMethod.GET, BASE + "/" + id, admin, null));
        assertThat(after.get("rates")).hasSize(1);
        assertThat(after.at("/rates/0/effectiveTo").isNull()).as("reopened").isTrue();
        assertThat(api.auditRows("GST_RATE", scheduledId).stream().map(r -> r.get("action")))
                .containsExactly("GST_RATE_CANCELLED", "GST_RATE_SCHEDULED");
        assertThat(overlaps("gst_rate", "hsn_code_id")).isEmpty();
    }

    @Test
    void lookupUsesTheIstBusinessDateIncludingTheMidnightBoundary() throws Exception {
        long id = createHsn("21069099", "5.00").get("id").asLong();
        LocalDate tomorrow = today.plusDays(1);
        api.call(
                HttpMethod.POST,
                BASE + "/" + id + "/gst-rates",
                admin,
                Map.of("rate", "18.00", "effectiveFrom", tomorrow.toString()));
        Instant midnightIst = tomorrow.atStartOfDay(BusinessTime.BUSINESS_ZONE).toInstant(); // 18:30 UTC the day before

        assertThat(taxService
                        .rateAt(world.organizationId, id, midnightIst.minusNanos(1000))
                        .orElseThrow()
                        .getRate())
                .as("23:59:59.999999 IST the day before")
                .isEqualByComparingTo("5.00");
        assertThat(taxService
                        .rateAt(world.organizationId, id, midnightIst)
                        .orElseThrow()
                        .getRate())
                .as("00:00 IST on the first day")
                .isEqualByComparingTo("18.00");
        assertThat(taxService
                        .rateAt(world.organizationId, id, midnightIst.plusSeconds(86_400 * 30))
                        .orElseThrow()
                        .getRate())
                .as("later")
                .isEqualByComparingTo("18.00");
        assertThat(taxService.rateAt(
                        world.organizationId,
                        id,
                        today.minusDays(1)
                                .atStartOfDay(BusinessTime.BUSINESS_ZONE)
                                .toInstant()))
                .as("before the first rate")
                .isEmpty();
        assertThat(taxService.rateAt(world.organizationId + 1_000_000, id, midnightIst))
                .as("other organization")
                .isEmpty();
    }

    @Test
    void branchStaffCanReadButNotChangeTax() throws Exception {
        long id = createHsn("1806", "5.00").get("id").asLong();
        String manager = api.accessTokenOf(world.tngManager);
        assertThat(api.call(HttpMethod.GET, BASE + "/" + id, manager, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.call(
                                HttpMethod.POST,
                                BASE + "/" + id + "/gst-rates",
                                manager,
                                Map.of(
                                        "rate",
                                        "5",
                                        "effectiveFrom",
                                        today.plusDays(2).toString()))
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }
}
