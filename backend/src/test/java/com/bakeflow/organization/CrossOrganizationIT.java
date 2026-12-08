package com.bakeflow.organization;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.request;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.catalog.TestImages;
import com.bakeflow.catalog.domain.ProductImage;
import com.bakeflow.catalog.domain.VariantCost;
import com.bakeflow.catalog.infrastructure.persistence.GstRateRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductImageRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantCostRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import com.bakeflow.shared.security.PublicEndpoint;
import com.bakeflow.shared.time.BusinessTime;
import com.bakeflow.support.IntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * NFR-34 / ADR-049: two organizations; <b>every</b> endpoint with an ID path variable (discovered at run time, so
 * later modules are covered automatically) is called by each organization's ORG_ADMIN with the <b>other</b>
 * organization's IDs: always {@code 404}, never data, nothing changed. Public endpoints are excluded (random keys).
 * A path variable without a known ID fails the test, so new modules must register their IDs here.
 */
@IntegrationTest
class CrossOrganizationIT extends StaffItSupport {

    private static final Pattern VARIABLE = Pattern.compile("\\{([^}]+)}");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlerMapping;

    @Autowired
    TestCatalog catalog;

    @Autowired
    com.bakeflow.inventory.TestStock stock;

    @Autowired
    VariantPriceRepository prices;

    @Autowired
    VariantCostRepository costs;

    @Autowired
    GstRateRepository rates;

    @Autowired
    ProductImageRepository images;

    OrganizationApi api;
    BranchWorld first;
    BranchWorld second;

    record Endpoint(HttpMethod method, String pattern, boolean multipart) {}

    @BeforeEach
    void setUp() {
        api = newApi();
        first = newWorld(api, "First Bakery");
        second = newWorld(api, "Second Bakery");
    }

    /** IDs of one organization for every known path variable. */
    private Map<String, Long> idsOf(BranchWorld world) throws Exception {
        api.login(world.tngStaff); // a session to revoke
        long sessionId = jdbc.queryForObject(
                "SELECT MAX(id) FROM staff_session WHERE staff_user_id = ?", Long.class, world.tngStaff.getId());
        TestCatalog.Item item = catalog.item(world.organizationId, "Cross", true);
        long priceId = prices.findAllByOrganizationIdAndVariantIdOrderByEffectiveFromDesc(
                        world.organizationId, item.variant().getId())
                .getFirst()
                .getId();
        long costId = costs.save(VariantCost.open(
                        world.organizationId,
                        item.variant().getId(),
                        new BigDecimal("10"),
                        Instant.parse("2026-01-01T00:00:00Z")))
                .getId();
        long rateId = rates.findAllByOrganizationIdAndHsnCodeIdOrderByEffectiveFromDesc(
                        world.organizationId, item.hsnCode().getId())
                .getFirst()
                .getId();
        long imageId = images.save(new ProductImage(
                        world.organizationId,
                        item.product().getId(),
                        java.util.UUID.randomUUID().toString().replace("-", "") + ".png",
                        "image/png",
                        10,
                        1,
                        1,
                        0))
                .getId();
        long batchId = stock.batch(
                        world.organizationId,
                        world.tng.getId(),
                        item.variant().getId(),
                        5,
                        Instant.now().plus(1, java.time.temporal.ChronoUnit.DAYS))
                .getId();
        jdbc.update(
                "INSERT INTO stock_adjustment (organization_id, branch_id, batch_id, variant_id, direction, quantity,"
                        + " reason, comment, status, requires_approval, approval_reason, expires_at, created_at,"
                        + " created_by, updated_at, updated_by) VALUES (?, ?, ?, ?, 'DECREASE', 1, 'COUNT_CORRECTION',"
                        + " 'cross check', 'PENDING', TRUE, 'NO_COST', UTC_TIMESTAMP(6) + INTERVAL 48 HOUR,"
                        + " UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM')",
                world.organizationId,
                world.tng.getId(),
                batchId,
                item.variant().getId());
        long adjustmentId = jdbc.queryForObject(
                "SELECT MAX(id) FROM stock_adjustment WHERE organization_id = ?", Long.class, world.organizationId);
        Map<String, Long> ids = new HashMap<>();
        ids.put("batchId", batchId);
        ids.put("adjustmentId", adjustmentId);
        ids.put("branchId", world.tng.getId());
        ids.put("staffId", world.tngStaff.getId());
        ids.put("sessionId", sessionId);
        ids.put("categoryId", item.category().getId());
        ids.put("hsnCodeId", item.hsnCode().getId());
        ids.put("rateId", rateId);
        ids.put("productId", item.product().getId());
        ids.put("variantId", item.variant().getId());
        ids.put("priceId", priceId);
        ids.put("costId", costId);
        ids.put("imageId", imageId);
        return ids;
    }

    private List<Endpoint> idEndpoints() {
        List<Endpoint> endpoints = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> entry :
                handlerMapping.getHandlerMethods().entrySet()) {
            if (entry.getValue().getMethod().isAnnotationPresent(PublicEndpoint.class)) {
                continue;
            }
            boolean multipartEndpoint = entry.getKey().getConsumesCondition().getConsumableMediaTypes().stream()
                    .anyMatch(MediaType.MULTIPART_FORM_DATA::includes);
            for (String pattern : entry.getKey().getPatternValues()) {
                if (!pattern.startsWith("/api/v1/")
                        || pattern.startsWith("/api/v1/platform/")
                        || !pattern.contains("{")) {
                    continue;
                }
                Set<RequestMethod> methods =
                        entry.getKey().getMethodsCondition().getMethods();
                for (RequestMethod method : methods.isEmpty() ? Set.of(RequestMethod.GET) : methods) {
                    endpoints.add(new Endpoint(HttpMethod.valueOf(method.name()), pattern, multipartEndpoint));
                }
            }
        }
        return endpoints;
    }

    @Test
    void discoversStaffBranchAndCatalogEndpoints() {
        assertThat(idEndpoints())
                .extracting(e -> e.method() + " " + e.pattern())
                .contains(
                        "GET /api/v1/staff/{staffId}",
                        "POST /api/v1/staff/{staffId}/sessions/{sessionId}/revoke",
                        "PUT /api/v1/branches/{branchId}/opening-hours",
                        "GET /api/v1/categories/{categoryId}",
                        "DELETE /api/v1/hsn-codes/{hsnCodeId}/gst-rates/{rateId}",
                        "PUT /api/v1/products/{productId}",
                        "POST /api/v1/variants/{variantId}/prices",
                        "DELETE /api/v1/variants/{variantId}/costs/{costId}",
                        "POST /api/v1/products/{productId}/images",
                        "DELETE /api/v1/products/{productId}/images/{imageId}",
                        "PUT /api/v1/branches/{branchId}/catalog/variants/{variantId}",
                        "POST /api/v1/branches/{branchId}/inventory/adjustments/{adjustmentId}/approve");
    }

    @Test
    void eachOrganizationGets404ForTheOtherOrganizationsIds() throws Exception {
        Map<String, Long> firstIds = idsOf(first);
        Map<String, Long> secondIds = idsOf(second);
        expectNotFound(first, secondIds, second);
        expectNotFound(second, firstIds, first);
    }

    @Test
    void ownOrganizationEndpointsReturnOnlyTheCallersOrganization() throws Exception {
        String token = api.accessTokenOf(first.admin);
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/organization", token, null))
                        .get("id")
                        .asLong())
                .isEqualTo(first.organizationId);
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/branches?active=all", token, null))
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .containsExactlyInAnyOrder(first.ann.getId(), first.tng.getId(), first.vel.getId());
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/staff?size=100", token, null))
                        .get("content")
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .doesNotContain(second.admin.getId(), second.tngStaff.getId());
        TestCatalog.Item theirs = catalog.item(second.organizationId, "Theirs", true);
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/products?size=100", token, null))
                        .get("content")
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .doesNotContain(theirs.product().getId());
        assertThat(api.body(api.call(HttpMethod.GET, "/api/v1/categories", token, null))
                        .valueStream()
                        .map(n -> n.get("id").asLong()))
                .doesNotContain(theirs.category().getId());
    }

    private void expectNotFound(BranchWorld caller, Map<String, Long> targetIds, BranchWorld target) throws Exception {
        String token = api.accessTokenOf(caller.admin);
        for (Endpoint endpoint : idEndpoints()) {
            String path = resolve(endpoint.pattern(), targetIds);
            MvcResult result;
            if (endpoint.multipart()) {
                result = mvc.perform(multipart(path)
                                .file(new MockMultipartFile("file", "x.png", "image/png", TestImages.png(2, 2)))
                                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                        .andReturn();
            } else {
                var builder = request(endpoint.method(), path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
                if (endpoint.method() != HttpMethod.GET && endpoint.method() != HttpMethod.DELETE) {
                    builder.contentType(MediaType.APPLICATION_JSON).content(validBody(caller, endpoint.pattern()));
                }
                result = mvc.perform(builder).andReturn();
            }
            String content = result.getResponse().getContentAsString();
            String description = endpoint.method() + " " + path + " → " + content;
            assertThat(result.getResponse().getStatus()).as(description).isEqualTo(404);
            assertThat(content).as(description).doesNotContain(target.tngStaff.getUsername(), "T. Nagar", "Cross ");
        }
        Integer revoked = jdbc.queryForObject(
                "SELECT COUNT(*) FROM staff_session WHERE staff_user_id = ? AND revoked_at IS NOT NULL",
                Integer.class,
                target.tngStaff.getId());
        assertThat(revoked).as("nothing changed in the other organization").isZero();
        Integer prices = jdbc.queryForObject(
                "SELECT COUNT(*) FROM variant_price WHERE organization_id = ?", Integer.class, target.organizationId);
        assertThat(prices).as("no price added in the other organization").isEqualTo(1);
    }

    private static String resolve(String pattern, Map<String, Long> ids) {
        Matcher matcher = VARIABLE.matcher(pattern);
        StringBuilder path = new StringBuilder();
        while (matcher.find()) {
            Long id = ids.get(matcher.group(1));
            assertThat(id)
                    .as("no test ID registered for {" + matcher.group(1) + "} in " + pattern)
                    .isNotNull();
            matcher.appendReplacement(path, String.valueOf(id));
        }
        matcher.appendTail(path);
        return path.toString();
    }

    /**
     * One body that satisfies every request record of these endpoints (unknown properties are ignored), so the
     * answer depends only on the IDs: an invalid body would get 400 before the service looks the ID up. A few keys
     * clash between records and are chosen per endpoint.
     */
    private String validBody(BranchWorld caller, String pattern) throws Exception {
        List<Map<String, Object>> week = new ArrayList<>();
        for (int day = 1; day <= 7; day++) {
            week.add(Map.of("dayOfWeek", day, "closed", false, "opensAt", "07:00", "closesAt", "21:00"));
        }
        Map<String, Object> body = new HashMap<>();
        body.put("version", 0);
        body.put("fullName", "Someone Else");
        body.put("roleCode", "BRANCH_MANAGER");
        body.put("branchIds", List.of(caller.tng.getId()));
        body.put("name", "Some Name");
        body.put("description", "Some description");
        body.put("address", Map.of("line1", "1 Road", "city", "Chennai", "pincode", "600001"));
        body.put("phone", "+914400000009");
        body.put("hasPickup", true);
        body.put("hasDelivery", false);
        body.put("openingHours", week);
        body.put("text", "probe");
        body.put("categoryId", 1);
        body.put("hsnCodeId", 1);
        body.put("foodType", "VEG");
        body.put("storageType", "AMBIENT");
        body.put("defaultShelfLifeHours", 24);
        body.put("displayOrder", 0);
        body.put("amount", "10.00");
        body.put("rate", "5.00");
        body.put("availablePos", false);
        body.put("availableOnline", false);
        body.put("lowStockThreshold", 0);
        if (pattern.contains("/gst-rates")) {
            body.put(
                    "effectiveFrom",
                    LocalDate.now(BusinessTime.BUSINESS_ZONE).plusDays(1).toString());
        }
        if (pattern.endsWith("/products/{productId}/variants")) {
            body.put("sku", "XORG-1");
        }
        if (pattern.startsWith("/api/v1/branches/{branchId}/catalog")) {
            body.put("version", null);
        }
        return json.writeValueAsString(body);
    }
}
