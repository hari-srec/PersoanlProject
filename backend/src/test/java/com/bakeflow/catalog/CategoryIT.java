package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.support.IntegrationTest;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Categories end to end (catalog-api.md §3). */
@IntegrationTest
class CategoryIT extends CatalogItSupport {

    private static final String BASE = "/api/v1/categories";

    OrganizationApi api;
    BranchWorld world;
    String admin;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Category Bakery");
        admin = api.accessTokenOf(world.admin);
    }

    private long create(String name) throws Exception {
        MvcResult result = api.call(HttpMethod.POST, BASE, admin, Map.of("name", name));
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        return api.body(result).get("id").asLong();
    }

    @Test
    void createUpdateDuplicatesAndAudit() throws Exception {
        long cakes = create("Cakes");
        MvcResult duplicate = api.call(HttpMethod.POST, BASE, admin, Map.of("name", "cakes"));
        assertThat(duplicate.getResponse().getStatus()).isEqualTo(409);
        assertThat(api.body(duplicate).get("code").asString()).isEqualTo("CATALOG_CATEGORY_NAME_TAKEN");

        MvcResult updated = api.call(
                HttpMethod.PUT,
                BASE + "/" + cakes,
                admin,
                Map.of("name", "Celebration Cakes", "description", "Whole cakes", "version", 0));
        assertThat(updated.getResponse().getStatus())
                .as(updated.getResponse().getContentAsString())
                .isEqualTo(200);
        assertThat(api.body(updated).get("version").asLong()).isEqualTo(1);
        Map<String, Object> audit = api.auditRows("CATEGORY", cakes).getFirst();
        assertThat(audit).containsEntry("action", "CATEGORY_UPDATED");
        assertThat(api.jsonOf(audit.get("after_state")).propertyNames())
                .containsExactlyInAnyOrder("name", "description");

        MvcResult stale = api.call(HttpMethod.PUT, BASE + "/" + cakes, admin, Map.of("name", "X", "version", 0));
        assertThat(api.body(stale).get("code").asString()).isEqualTo("SHARED_CONFLICT");
        MvcResult noVersion = api.call(HttpMethod.PUT, BASE + "/" + cakes, admin, Map.of("name", "X"));
        assertThat(noVersion.getResponse().getStatus()).isEqualTo(400);
    }

    @Test
    void reorderNeedsEveryCategoryOnce() throws Exception {
        long a = create("Breads");
        long b = create("Cakes");
        long c = create("Cookies");

        MvcResult missing = api.call(HttpMethod.PUT, BASE + "/order", admin, Map.of("categoryIds", List.of(c, a)));
        assertThat(missing.getResponse().getStatus()).isEqualTo(400);
        MvcResult twice = api.call(HttpMethod.PUT, BASE + "/order", admin, Map.of("categoryIds", List.of(c, a, a)));
        assertThat(twice.getResponse().getStatus()).isEqualTo(400);

        MvcResult ordered = api.call(HttpMethod.PUT, BASE + "/order", admin, Map.of("categoryIds", List.of(c, a, b)));
        assertThat(ordered.getResponse().getStatus()).isEqualTo(200);
        JsonNode list = api.body(api.call(HttpMethod.GET, BASE, admin, null));
        assertThat(list.valueStream().map(n -> n.get("id").asLong())).containsExactly(c, a, b);
        assertThat(list.valueStream().map(n -> n.get("displayOrder").asInt())).containsExactly(0, 1, 2);
        assertThat(api.auditRows("CATEGORY", "null")).isEmpty(); // reorder rows have no entity id
        assertThat(jdbc.queryForObject(
                        "SELECT COUNT(*) FROM audit_log WHERE action = 'CATEGORIES_REORDERED' AND organization_id = ?",
                        Integer.class,
                        world.organizationId))
                .isEqualTo(1);
    }

    @Test
    void deactivateFiltersAndPermissions() throws Exception {
        long cakes = create("Cakes");
        assertThat(api.call(HttpMethod.POST, BASE + "/" + cakes + "/deactivate", admin, version(0))
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.body(api.call(HttpMethod.POST, BASE + "/" + cakes + "/deactivate", admin, version(1)))
                        .get("code")
                        .asString())
                .isEqualTo("SHARED_CONFLICT");
        assertThat(api.body(api.call(HttpMethod.GET, BASE + "?active=true", admin, null)))
                .isEmpty();
        assertThat(api.body(api.call(HttpMethod.GET, BASE + "?active=false", admin, null)))
                .hasSize(1);
        assertThat(api.call(HttpMethod.GET, BASE + "?active=maybe", admin, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);

        String staff = api.accessTokenOf(world.tngStaff);
        assertThat(api.call(HttpMethod.GET, BASE, staff, null).getResponse().getStatus())
                .isEqualTo(200);
        MvcResult forbidden = api.call(HttpMethod.POST, BASE, staff, Map.of("name", ""));
        assertThat(forbidden.getResponse().getStatus())
                .as("permission before validation (TD-21)")
                .isEqualTo(403);
        String superToken = api.accessTokenOf(api.staff("SUPER_ADMIN", null));
        assertThat(api.call(HttpMethod.GET, BASE, superToken, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }
}
