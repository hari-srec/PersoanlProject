package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.support.IntegrationTest;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Products and variants end to end (catalog-api.md §5). */
@IntegrationTest
class ProductIT extends CatalogItSupport {

    OrganizationApi api;
    BranchWorld world;
    String admin;
    TestCatalog.Item base;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Product Bakery");
        admin = api.accessTokenOf(world.admin);
        base = catalog.item(world.organizationId, "Base", true);
    }

    private Map<String, Object> body(String name, List<Map<String, String>> variants) {
        Map<String, Object> body = new HashMap<>();
        body.put("name", name);
        body.put("categoryId", base.category().getId());
        body.put("hsnCodeId", base.hsnCode().getId());
        body.put("foodType", "EGG");
        body.put("storageType", "CHILLED");
        body.put("defaultShelfLifeHours", 48);
        body.put("allergens", List.of("MILK", "GLUTEN", "EGG"));
        if (variants != null) {
            body.put("variants", variants);
        }
        return body;
    }

    private JsonNode create(String name, String... skus) throws Exception {
        List<Map<String, String>> variants = new java.util.ArrayList<>();
        for (String sku : skus) {
            variants.add(Map.of("sku", sku, "name", sku.substring(sku.lastIndexOf('-') + 1) + " g"));
        }
        MvcResult result = api.call(HttpMethod.POST, "/api/v1/products", admin, body(name, variants));
        assertThat(result.getResponse().getStatus())
                .as(result.getResponse().getContentAsString())
                .isEqualTo(201);
        assertThat(result.getResponse().getHeader(HttpHeaders.LOCATION)).startsWith("/api/v1/products/");
        return api.body(result);
    }

    @Test
    void createsProductWithVariantsAndAudit() throws Exception {
        JsonNode product = create("Black Forest Cake", "CAKE-BF-500", "CAKE-BF-1000");

        assertThat(product.get("allergens").valueStream().map(JsonNode::asString))
                .containsExactly("GLUTEN", "MILK", "EGG");
        assertThat(product.get("variants").valueStream().map(v -> v.get("sku").asString()))
                .containsExactly("CAKE-BF-500", "CAKE-BF-1000");
        assertThat(product.at("/variants/0/currentPrice").isNull())
                .as("prices are set separately")
                .isTrue();
        assertThat(product.at("/category/name").asString())
                .isEqualTo(base.category().getName());
        Map<String, Object> audit =
                api.auditRows("PRODUCT", product.get("id").asLong()).getFirst();
        assertThat(audit).containsEntry("action", "PRODUCT_CREATED");
        assertThat(api.jsonOf(audit.get("after_state")).get("skus")).hasSize(2);
    }

    @Test
    void rejectsDuplicatesMissingVariantsAndBadReferences() throws Exception {
        create("Plum Cake", "CAKE-PLUM-500");
        assertThat(api.body(api.call(
                                HttpMethod.POST,
                                "/api/v1/products",
                                admin,
                                body("Plum Cake 2", List.of(Map.of("sku", "CAKE-PLUM-500", "name", "x")))))
                        .get("code")
                        .asString())
                .isEqualTo("CATALOG_SKU_TAKEN");
        assertThat(api.body(api.call(
                                HttpMethod.POST,
                                "/api/v1/products",
                                admin,
                                body("plum cake", List.of(Map.of("sku", "CAKE-PLUM-2", "name", "x")))))
                        .get("code")
                        .asString())
                .isEqualTo("CATALOG_PRODUCT_NAME_TAKEN");
        assertThat(api.body(api.call(
                                HttpMethod.POST,
                                "/api/v1/products",
                                admin,
                                body(
                                        "Twin SKU",
                                        List.of(
                                                Map.of("sku", "TWIN-1", "name", "a"),
                                                Map.of("sku", "TWIN-1", "name", "b")))))
                        .get("code")
                        .asString())
                .isEqualTo("CATALOG_SKU_TAKEN");
        assertThat(api.call(HttpMethod.POST, "/api/v1/products", admin, body("No Variants", List.of()))
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);
        assertThat(api.call(
                                HttpMethod.POST,
                                "/api/v1/products",
                                admin,
                                body("Lower SKU", List.of(Map.of("sku", "cake-1", "name", "x"))))
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);

        Map<String, Object> unknownCategory = body("Ghost", List.of(Map.of("sku", "GHOST-1", "name", "x")));
        unknownCategory.put("categoryId", 99_999_999);
        MvcResult ghost = api.call(HttpMethod.POST, "/api/v1/products", admin, unknownCategory);
        assertThat(api.body(ghost).at("/errors/0/field").asString()).isEqualTo("categoryId");

        api.call(HttpMethod.POST, "/api/v1/categories/" + base.category().getId() + "/deactivate", admin, version(0));
        MvcResult inactive = api.call(
                HttpMethod.POST,
                "/api/v1/products",
                admin,
                body("Inactive Cat", List.of(Map.of("sku", "INACT-1", "name", "x"))));
        assertThat(api.body(inactive).get("code").asString()).isEqualTo("CATALOG_CATEGORY_INACTIVE");
    }

    @Test
    void updateVariantsAndDeactivation() throws Exception {
        JsonNode product = create("Croissant", "PAS-CRO-1");
        long id = product.get("id").asLong();

        Map<String, Object> update = body("Butter Croissant", null);
        update.put("version", 0);
        update.put("storageType", "AMBIENT");
        MvcResult updated = api.call(HttpMethod.PUT, "/api/v1/products/" + id, admin, update);
        assertThat(updated.getResponse().getStatus())
                .as(updated.getResponse().getContentAsString())
                .isEqualTo(200);
        JsonNode after = api.jsonOf(api.auditRows("PRODUCT", id).getFirst().get("after_state"));
        assertThat(after.propertyNames()).containsExactlyInAnyOrder("name", "storageType");
        assertThat(api.body(api.call(HttpMethod.PUT, "/api/v1/products/" + id, admin, update))
                        .get("code")
                        .asString())
                .isEqualTo("SHARED_CONFLICT");

        MvcResult added = api.call(
                HttpMethod.POST,
                "/api/v1/products/" + id + "/variants",
                admin,
                Map.of("sku", "PAS-CRO-6", "name", "Box of 6"));
        assertThat(added.getResponse().getStatus()).isEqualTo(201);
        long variantId = api.body(added).get("id").asLong();
        MvcResult skuChange = api.call(
                HttpMethod.PUT,
                "/api/v1/variants/" + variantId,
                admin,
                Map.of("sku", "PAS-CRO-7", "name", "Box", "displayOrder", 1, "version", 0));
        assertThat(api.body(skuChange).at("/errors/0/field").asString()).isEqualTo("sku");
        assertThat(api.call(HttpMethod.POST, "/api/v1/variants/" + variantId + "/deactivate", admin, version(0))
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.call(HttpMethod.POST, "/api/v1/products/" + id + "/deactivate", admin, version(1))
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
    }

    @Test
    void listFiltersSearchAndSortWhitelist() throws Exception {
        create("Honey Cake", "CAKE-HONEY-1");
        create("Veg Puff", "PUFF-VEG-1");
        JsonNode list = api.body(api.call(HttpMethod.GET, "/api/v1/products?q=puff", admin, null));
        assertThat(list.get("content").valueStream().map(n -> n.get("name").asString()))
                .containsExactly("Veg Puff");
        assertThat(list.at("/content/0/variantCount").asInt()).isEqualTo(1);
        assertThat(api.call(HttpMethod.GET, "/api/v1/products?sort=hsnCodeId,asc", admin, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(400);
        String staff = api.accessTokenOf(world.tngStaff);
        assertThat(api.call(HttpMethod.GET, "/api/v1/products", staff, null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(200);
        assertThat(api.call(HttpMethod.POST, "/api/v1/products", staff, Map.of())
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
    }
}
