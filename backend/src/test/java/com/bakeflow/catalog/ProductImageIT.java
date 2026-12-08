package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import com.bakeflow.support.IntegrationTest;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;

/** Image upload and public read end to end (catalog-api.md §8, ADR-059). */
@IntegrationTest
class ProductImageIT extends CatalogItSupport {

    OrganizationApi api;
    BranchWorld world;
    String admin;
    TestCatalog.Item item;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Image Bakery");
        admin = api.accessTokenOf(world.admin);
        item = catalog.item(world.organizationId, "Photographed", true);
    }

    private MvcResult upload(long productId, String token, String fileName, String declaredType, byte[] bytes)
            throws Exception {
        return mvc.perform(multipart("/api/v1/products/" + productId + "/images")
                        .file(new MockMultipartFile("file", fileName, declaredType, bytes))
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andReturn();
    }

    @Test
    void uploadsDetectsTheRealTypeAndServesItPubliclyWithSafeHeaders() throws Exception {
        MvcResult uploaded =
                upload(item.product().getId(), admin, "../../../evil.jpg", "image/jpeg", TestImages.png(64, 48));
        assertThat(uploaded.getResponse().getStatus())
                .as(uploaded.getResponse().getContentAsString())
                .isEqualTo(201);
        JsonNode image = api.body(uploaded);
        String url = image.get("url").asString();
        assertThat(url).matches("^/api/v1/product-images/[0-9a-f]{32}\\.png$");
        assertThat(image.get("contentType").asString())
                .as("from the content, not the name or declared type")
                .isEqualTo("image/png");
        assertThat(Files.exists(Path.of("target/test-files/evil.jpg")))
                .as("client file name never used")
                .isFalse();

        MvcResult served = mvc.perform(get(url)).andReturn(); // no token
        assertThat(served.getResponse().getStatus()).isEqualTo(200);
        assertThat(served.getResponse().getContentType()).isEqualTo("image/png");
        assertThat(served.getResponse().getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
        assertThat(served.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION))
                .startsWith("inline");
        assertThat(served.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).contains("immutable");
        assertThat(served.getResponse().getContentAsByteArray())
                .startsWith((byte) 0x89, (byte) 'P', (byte) 'N', (byte) 'G');

        JsonNode product = api.body(
                api.call(HttpMethod.GET, "/api/v1/products/" + item.product().getId(), admin, null));
        assertThat(product.at("/images/0/url").asString()).isEqualTo(url);
        assertThat(api.auditRows("PRODUCT_IMAGE", image.get("id").asLong()).getFirst())
                .containsEntry("action", "PRODUCT_IMAGE_ADDED");
    }

    @Test
    void rejectsDisguisedOversizedAndTooManyImages() throws Exception {
        long product = item.product().getId();
        MvcResult disguised = upload(
                product, admin, "photo.png", "image/png", "#!/bin/sh\necho owned\n".getBytes(StandardCharsets.UTF_8));
        assertThat(disguised.getResponse().getStatus()).isEqualTo(400);
        assertThat(api.body(disguised).get("code").asString()).isEqualTo("CATALOG_IMAGE_INVALID");

        byte[] oversized = new byte[3 * 1024 * 1024];
        System.arraycopy(TestImages.png(1, 1), 0, oversized, 0, 8);
        MvcResult tooLarge = upload(product, admin, "big.png", "image/png", oversized);
        assertThat(tooLarge.getResponse().getStatus()).isEqualTo(413);
        assertThat(api.body(tooLarge).get("code").asString()).isEqualTo("SHARED_PAYLOAD_TOO_LARGE");

        for (int i = 0; i < 5; i++) {
            assertThat(upload(product, admin, "p" + i + ".jpg", "image/jpeg", TestImages.jpeg(8, 8))
                            .getResponse()
                            .getStatus())
                    .isEqualTo(201);
        }
        MvcResult sixth = upload(product, admin, "p6.jpg", "image/jpeg", TestImages.jpeg(8, 8));
        assertThat(api.body(sixth).get("code").asString()).isEqualTo("CATALOG_IMAGE_LIMIT");
    }

    @Test
    void publicReadOnlyByWellFormedExistingKeys() throws Exception {
        for (String bad : new String[] {
            "/api/v1/product-images/..%2F..%2Fapplication.yml",
            "/api/v1/product-images/0123456789abcdef0123456789abcdef.png",
            "/api/v1/product-images/evil.png",
            "/api/v1/product-images/0123456789ABCDEF0123456789ABCDEF.png"
        }) {
            int status = mvc.perform(get(bad)).andReturn().getResponse().getStatus();
            assertThat(status).as(bad).isIn(400, 404);
        }
    }

    @Test
    void deleteRemovesTheFileAndPermissionsAndOrganizationsAreEnforced() throws Exception {
        JsonNode image = api.body(upload(item.product().getId(), admin, "a.jpg", "image/jpeg", TestImages.jpeg(8, 8)));
        String url = image.get("url").asString();
        String key = url.substring(url.lastIndexOf('/') + 1);
        assertThat(Files.exists(Path.of("target/test-files", key))).isTrue();

        assertThat(api.call(
                                HttpMethod.DELETE,
                                "/api/v1/products/" + item.product().getId() + "/images/"
                                        + image.get("id").asLong(),
                                admin,
                                null)
                        .getResponse()
                        .getStatus())
                .isEqualTo(204);
        assertThat(mvc.perform(get(url)).andReturn().getResponse().getStatus()).isEqualTo(404);
        assertThat(Files.exists(Path.of("target/test-files", key)))
                .as("file deleted after commit")
                .isFalse();

        String manager = api.accessTokenOf(world.tngManager);
        assertThat(upload(item.product().getId(), manager, "a.jpg", "image/jpeg", TestImages.jpeg(8, 8))
                        .getResponse()
                        .getStatus())
                .isEqualTo(403);
        TestCatalog.Item foreign = catalog.item(1L, "Foreign", false);
        assertThat(upload(foreign.product().getId(), admin, "a.jpg", "image/jpeg", TestImages.jpeg(8, 8))
                        .getResponse()
                        .getStatus())
                .isEqualTo(404);
    }
}
