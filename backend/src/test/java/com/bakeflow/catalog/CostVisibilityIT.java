package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.support.IntegrationTest;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.RequestMethod;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.mvc.method.RequestMappingInfo;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

/**
 * Owner requirement / ADR-057: cost data never appears in any response except {@code /variants/{variantId}/costs},
 * for any role. Discovers every catalog GET endpoint at run time (new endpoints are covered automatically), calls it
 * as ORG_ADMIN, BRANCH_MANAGER and BRANCH_STAFF, and also checks the write responses that return variant data.
 */
@IntegrationTest
class CostVisibilityIT extends CatalogItSupport {

    private static final String COST = "37.21";
    private static final Pattern COST_KEY = Pattern.compile("\"[a-zA-Z]*[cC]ost[a-zA-Z]*\"\\s*:");
    private static final Set<String> CATALOG_PREFIXES =
            Set.of("/api/v1/products", "/api/v1/variants", "/api/v1/categories", "/api/v1/hsn-codes");

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    RequestMappingHandlerMapping handlerMapping;

    OrganizationApi api;
    BranchWorld world;
    TestCatalog.Item item;
    String admin;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Cost Bakery");
        admin = api.accessTokenOf(world.admin);
        item = catalog.item(world.organizationId, "Costed", true);
        MvcResult cost = api.call(
                HttpMethod.POST,
                "/api/v1/variants/" + item.variant().getId() + "/costs",
                admin,
                Map.of("amount", COST));
        assertThat(cost.getResponse().getStatus()).isEqualTo(201);
    }

    private List<String> catalogGetPaths() {
        List<String> paths = new ArrayList<>();
        for (Map.Entry<RequestMappingInfo, HandlerMethod> e :
                handlerMapping.getHandlerMethods().entrySet()) {
            if (!e.getKey().getMethodsCondition().getMethods().contains(RequestMethod.GET)) {
                continue;
            }
            for (String pattern : e.getKey().getPatternValues()) {
                boolean catalogPath = CATALOG_PREFIXES.stream().anyMatch(pattern::startsWith)
                        || pattern.startsWith("/api/v1/branches/{branchId}/catalog");
                if (catalogPath) {
                    paths.add(pattern);
                }
            }
        }
        return paths;
    }

    private String resolve(String pattern) {
        return pattern.replace("{productId}", String.valueOf(item.product().getId()))
                .replace("{variantId}", String.valueOf(item.variant().getId()))
                .replace("{categoryId}", String.valueOf(item.category().getId()))
                .replace("{hsnCodeId}", String.valueOf(item.hsnCode().getId()))
                .replace("{branchId}", String.valueOf(world.tng.getId()));
    }

    @Test
    void discoversTheCatalogReadEndpoints() {
        assertThat(catalogGetPaths())
                .contains(
                        "/api/v1/products",
                        "/api/v1/products/{productId}",
                        "/api/v1/variants/{variantId}",
                        "/api/v1/variants/{variantId}/prices",
                        "/api/v1/variants/{variantId}/costs");
    }

    @Test
    void noReadEndpointLeaksCostsToAnyRole() throws Exception {
        Map<String, String> tokens = Map.of(
                "ORG_ADMIN", admin,
                "BRANCH_MANAGER", api.accessTokenOf(world.tngManager),
                "BRANCH_STAFF", api.accessTokenOf(world.tngStaff));
        for (String pattern : catalogGetPaths()) {
            for (Map.Entry<String, String> role : tokens.entrySet()) {
                MvcResult result = api.call(HttpMethod.GET, resolve(pattern), role.getValue(), null);
                String body = result.getResponse().getContentAsString();
                String description = role.getKey() + " GET " + pattern;
                if (pattern.endsWith("/costs")) {
                    assertThat(result.getResponse().getStatus())
                            .as(description)
                            .isEqualTo("ORG_ADMIN".equals(role.getKey()) ? 200 : 403);
                    continue;
                }
                assertThat(result.getResponse().getStatus())
                        .as(description + " → " + body)
                        .isLessThan(500);
                assertThat(body).as(description + ": no cost amount").doesNotContain(COST);
                assertThat(COST_KEY.matcher(body).find())
                        .as(description + ": no cost field in " + body)
                        .isFalse();
            }
        }
    }

    @Test
    void writeResponsesWithVariantDataContainNoCosts() throws Exception {
        long variant = item.variant().getId();
        List<String> bodies = List.of(
                api.call(HttpMethod.POST, "/api/v1/variants/" + variant + "/prices", admin, Map.of("amount", "110.00"))
                        .getResponse()
                        .getContentAsString(),
                api.call(
                                HttpMethod.PUT,
                                "/api/v1/variants/" + variant,
                                admin,
                                Map.of("name", "Large", "displayOrder", 0, "version", 0))
                        .getResponse()
                        .getContentAsString(),
                api.call(
                                HttpMethod.POST,
                                "/api/v1/products/" + item.product().getId() + "/variants",
                                admin,
                                Map.of("sku", TestCatalog.unique("NEW"), "name", "Mini"))
                        .getResponse()
                        .getContentAsString());
        for (String body : bodies) {
            assertThat(body).doesNotContain(COST);
            assertThat(COST_KEY.matcher(body).find()).as(body).isFalse();
        }
    }
}
