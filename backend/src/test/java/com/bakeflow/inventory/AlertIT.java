package com.bakeflow.inventory;

import static org.assertj.core.api.Assertions.assertThat;

import com.bakeflow.catalog.TestCatalog;
import com.bakeflow.inventory.domain.InventoryBatch;
import com.bakeflow.organization.BranchWorld;
import com.bakeflow.organization.OrganizationApi;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import tools.jackson.databind.JsonNode;

/** Alerts computed on read (FR-BR-12, FR-BR-14, ADR-068). */
@InventoryIntegrationTest
class AlertIT extends InventoryItSupport {

    OrganizationApi api;
    BranchWorld world;
    String staff;
    String manager;

    @BeforeEach
    void setUp() throws Exception {
        api = newApi();
        world = newWorld(api, "Alert Bakery");
        staff = api.accessTokenOf(world.tngStaff);
        manager = api.accessTokenOf(world.tngManager);
    }

    @Test
    void alertsListNearExpiryExpiredLowStockBlockedAndPending() throws Exception {
        TestCatalog.Item cake = stockedItem(world, "Cake");
        TestCatalog.Item bun = stockedItem(world, "Bun");
        TestCatalog.Item tart = stockedItem(world, "Tart");
        threshold(bun, 10);
        threshold(tart, 3);
        long tng = world.tng.getId();
        InventoryBatch soon =
                stock.batch(world.organizationId, tng, cake.variant().getId(), 4, hours(3));
        InventoryBatch later =
                stock.batch(world.organizationId, tng, cake.variant().getId(), 4, hours(5));
        InventoryBatch expired =
                stock.batch(world.organizationId, tng, cake.variant().getId(), 2, hours(-1));
        stock.batch(world.organizationId, tng, bun.variant().getId(), 6, hours(48));
        InventoryBatch blocked =
                stock.batch(world.organizationId, tng, tart.variant().getId(), 5, hours(48));
        jdbc.update("UPDATE inventory_batch SET status = 'BLOCKED' WHERE id = ?", blocked.getId());
        jdbc.update(
                "INSERT INTO stock_adjustment (organization_id, branch_id, batch_id, variant_id, direction, quantity,"
                        + " reason, comment, status, requires_approval, approval_reason, expires_at, created_at, created_by,"
                        + " updated_at, updated_by) VALUES (?, ?, ?, ?, 'DECREASE', 1, 'COUNT_CORRECTION', 'count', 'PENDING',"
                        + " TRUE, 'NO_COST', UTC_TIMESTAMP(6) + INTERVAL 48 HOUR, UTC_TIMESTAMP(6), ?, UTC_TIMESTAMP(6),"
                        + " 'SYSTEM')",
                world.organizationId,
                tng,
                later.getId(),
                cake.variant().getId(),
                "STAFF:" + world.annStaff.getId());

        JsonNode alerts = get(manager, "");
        assertThat(alerts.get("nearExpiryHours").asInt()).isEqualTo(4);
        assertThat(ids(alerts.get("nearExpiry"))).containsExactly(soon.getId());
        assertThat(ids(alerts.get("expired"))).containsExactly(expired.getId());
        assertThat(alerts.get("lowStock")
                        .valueStream()
                        .map(l -> l.get("variantId").asLong() + ":"
                                + l.get("sellableQuantity").asInt() + "/"
                                + l.get("threshold").asInt()))
                .as("bun 6 < 10; tart blocked → 0 < 3; cake has no threshold")
                .containsExactlyInAnyOrder(
                        bun.variant().getId() + ":6/10", tart.variant().getId() + ":0/3");
        assertThat(ids(alerts.get("blocked"))).containsExactly(blocked.getId());
        assertThat(alerts.get("pendingAdjustments"))
                .as("approvers see everyone's")
                .hasSize(1);
        assertThat(get(staff, "").get("pendingAdjustments"))
                .as("others see only their own")
                .isEmpty();

        JsonNode summary = get(manager, "/summary");
        assertThat(summary.get("nearExpiry").asInt()).isEqualTo(1);
        assertThat(summary.get("expired").asInt()).isEqualTo(1);
        assertThat(summary.get("lowStock").asInt()).isEqualTo(2);
        assertThat(summary.get("blocked").asInt()).isEqualTo(1);
        assertThat(summary.get("pendingAdjustments").asInt()).isEqualTo(1);
        assertThat(summary.get("total").asInt()).isEqualTo(6);

        jdbc.update(
                "UPDATE organization_setting SET near_expiry_hours = 6 WHERE organization_id = ?",
                world.organizationId);
        assertThat(ids(get(manager, "").get("nearExpiry"))).containsExactly(soon.getId(), later.getId());
        assertThat(api.call(HttpMethod.GET, "/api/v1/branches/" + tng + "/inventory/alerts", staff, null)
                        .getResponse()
                        .getContentAsString())
                .doesNotContain("unitCost", "valueAtCost\":\"");
    }

    private void threshold(TestCatalog.Item item, int threshold) {
        jdbc.update(
                "UPDATE branch_variant_availability SET low_stock_threshold = ? WHERE branch_id = ? AND variant_id = ?",
                threshold,
                world.tng.getId(),
                item.variant().getId());
    }

    private JsonNode get(String token, String suffix) throws Exception {
        return api.body(api.call(
                HttpMethod.GET, "/api/v1/branches/" + world.tng.getId() + "/inventory/alerts" + suffix, token, null));
    }

    private static java.util.List<Long> ids(JsonNode list) {
        return list.valueStream().map(n -> n.get("id").asLong()).toList();
    }

    private static Instant hours(int h) {
        return Instant.now().plus(h, ChronoUnit.HOURS);
    }
}
