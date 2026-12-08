package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.support.IntegrationTest;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Branch catalog and availability (catalog-api.md §7, ADR-048, ADR-058). */
@IntegrationTest
class BranchCatalogIT extends CatalogItSupport {

    @Autowired
    CatalogApi catalogApi;

    OrganizationApi api;
    BranchWorld world;
    TestCatalog.Item priced;
    TestCatalog.Item unpriced;
    String manager;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Availability Bakery");
        priced = catalog.item(world.organizationId, "Priced", true);
        unpriced = catalog.item(world.organizationId, "Unpriced", false);
        manager = api.accessTokenOf(world.tngManager);
    }

    private String path(long branchId, long variantId) {
        return "/api/v1/branches/" + branchId + "/catalog/variants/" + variantId;
    }

    private static Map<String, Object> flags(boolean pos, boolean online, int threshold, Long version) {
        Map<String, Object> body = new HashMap<>();
        body.put("availablePos", pos);
        body.put("availableOnline", online);
        body.put("lowStockThreshold", threshold);
        body.put("version", version);
        return body;
    }

    @Test
    void managerSetsAvailabilityForOwnBranchAndTheReadApiAgrees() throws Exception {
        long variant = priced.variant().getId();
        MvcResult set =
                api.call(HttpMethod.PUT, path(world.tng.getId(), variant), manager, flags(true, false, 3, null));
        assertThat(set.getResponse().getStatus())
                .as(set.getResponse().getContentAsString())
                .isEqualTo(200);
        JsonNode item = api.body(set);
        assertThat(item.get("availablePos").asBoolean()).isTrue();
        assertThat(item.get("lowStockThreshold").asInt()).isEqualTo(3);
        assertThat(item.get("version").asLong()).isZero();

        assertThat(catalogApi.isSoldAt(
                        world.organizationId, world.tng.getId(), variant, SalesChannel.POS, Instant.now()))
                .isTrue();
        assertThat(catalogApi.isSoldAt(
                        world.organizationId, world.tng.getId(), variant, SalesChannel.ONLINE, Instant.now()))
                .isFalse();
        assertThat(catalogApi.isSoldAt(
                        world.organizationId, world.ann.getId(), variant, SalesChannel.POS, Instant.now()))
                .isFalse();

        Map<String, Object> audit = api.auditRows(
                        "BRANCH_VARIANT_AVAILABILITY",
                        item.get("version").asLong() == 0
                                ? jdbc.queryForObject(
                                        "SELECT id FROM branch_variant_availability WHERE branch_id = ? AND variant_id = ?",
                                        Long.class,
                                        world.tng.getId(),
                                        variant)
                                : 0L)
                .getFirst();
        assertThat(audit)
                .containsEntry("action", "BRANCH_AVAILABILITY_CHANGED")
                .containsEntry("actor_role", "BRANCH_MANAGER");

        assertThat(api.body(api.call(
                                HttpMethod.PUT,
                                path(world.tng.getId(), variant),
                                manager,
                                flags(false, false, 0, null)))
                        .get("code")
                        .asString())
                .as("version required once the row exists")
                .isEqualTo("SHARED_CONFLICT");
        assertThat(api.call(HttpMethod.PUT, path(world.tng.getId(), variant), manager, flags(false, false, 0, 0L))
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
    }

    @Test
    void notSellableOrInactiveVariantsCannotBeSwitchedOnButCanBeSwitchedOff() throws Exception {
        MvcResult unsellable = api.call(
                HttpMethod.PUT,
                path(world.tng.getId(), unpriced.variant().getId()),
                manager,
                flags(true, false, 0, null));
        assertThat(unsellable.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(unsellable).get("code").asString()).isEqualTo("CATALOG_VARIANT_NOT_SELLABLE");
        assertThat(api.call(
                                HttpMethod.PUT,
                                path(world.tng.getId(), unpriced.variant().getId()),
                                manager,
                                flags(false, false, 5, null))
                        .getResponse()
                        .getStatus())
                .as("thresholds can be set without selling")
                .isEqualTo(200);

        String admin = api.accessTokenOf(world.admin);
        api.call(HttpMethod.POST, "/api/v1/variants/" + priced.variant().getId() + "/deactivate", admin, version(0));
        MvcResult inactive = api.call(
                HttpMethod.PUT,
                path(world.tng.getId(), priced.variant().getId()),
                manager,
                flags(true, false, 0, null));
        assertThat(api.body(inactive).get("code").asString()).isEqualTo("CATALOG_VARIANT_INACTIVE");
    }

    @Test
    void branchScopeAndPermissions() throws Exception {
        long variant = priced.variant().getId();
        MvcResult otherBranch =
                api.call(HttpMethod.PUT, path(world.ann.getId(), variant), manager, flags(true, false, 0, null));
        assertThat(api.body(otherBranch).get("code").asString()).isEqualTo("ORGANIZATION_BRANCH_ACCESS_DENIED");
        String staff = api.accessTokenOf(world.tngStaff);
        assertThat(api.call(HttpMethod.GET, "/api/v1/branches/" + world.tng.getId() + "/catalog", staff, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.call(HttpMethod.PUT, path(world.tng.getId(), variant), staff, flags(true, false, 0, null))
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
        assertThat(api.call(HttpMethod.PUT, path(world.tng.getId(), 99_999_999L), manager, flags(false, false, 0, null))
                        .getResponse()
                        .getStatus())
                .as("unknown variant")
                .isEqualTo(404);
    }

    @Test
    void catalogListShowsSellabilityAndFiltersAvailableItems() throws Exception {
        api.call(
                HttpMethod.PUT, path(world.tng.getId(), priced.variant().getId()), manager, flags(true, true, 2, null));

        JsonNode all =
                api.body(api.call(HttpMethod.GET, "/api/v1/branches/" + world.tng.getId() + "/catalog", manager, null));
        JsonNode pricedRow = all.valueStream()
                .filter(n -> n.get("variantId").asLong() == priced.variant().getId())
                .findFirst()
                .orElseThrow();
        JsonNode unpricedRow = all.valueStream()
                .filter(n -> n.get("variantId").asLong() == unpriced.variant().getId())
                .findFirst()
                .orElseThrow();
        assertThat(pricedRow.get("sellable").asBoolean()).isTrue();
        assertThat(pricedRow.get("currentPrice").asString()).isEqualTo("100.00");
        assertThat(unpricedRow.get("sellable").asBoolean()).isFalse();
        assertThat(unpricedRow.get("version").isNull()).isTrue();

        JsonNode available = api.body(api.call(
                HttpMethod.GET,
                "/api/v1/branches/" + world.tng.getId() + "/catalog?availableOnly=true",
                manager,
                null));
        assertThat(available.valueStream().map(n -> n.get("variantId").asLong()))
                .containsExactly(priced.variant().getId());
    }
}
