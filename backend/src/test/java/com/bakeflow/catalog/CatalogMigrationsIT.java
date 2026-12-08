package com.bakeflow.catalog;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.bakeflow.catalog.domain.Allergen;
import com.bakeflow.catalog.domain.Product;
import com.bakeflow.catalog.domain.VariantCost;
import com.bakeflow.catalog.domain.VariantPrice;
import com.bakeflow.catalog.infrastructure.persistence.GstRateRepository;
import com.bakeflow.catalog.infrastructure.persistence.ProductRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantCostRepository;
import com.bakeflow.catalog.infrastructure.persistence.VariantPriceRepository;
import com.bakeflow.organization.OrganizationAccessApi;
import com.bakeflow.organization.OrganizationDirectoryApi;
import com.bakeflow.organization.TestOrganizations;
import com.bakeflow.organization.domain.Organization;
import com.bakeflow.organization.infrastructure.persistence.BranchRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationRepository;
import com.bakeflow.organization.infrastructure.persistence.OrganizationSettingRepository;
import com.bakeflow.shared.error.BakeFlowException;
import com.bakeflow.support.IntegrationTest;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;

/** Database guarantees of the catalog tables (data-dictionary §6) and the entity mappings. */
@IntegrationTest
class CatalogMigrationsIT {

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    TestCatalog catalog;

    @Autowired
    OrganizationRepository organizations;

    @Autowired
    OrganizationSettingRepository settings;

    @Autowired
    BranchRepository branches;

    @Autowired
    ProductRepository products;

    @Autowired
    VariantPriceRepository prices;

    @Autowired
    VariantCostRepository costs;

    @Autowired
    GstRateRepository rates;

    @Autowired
    OrganizationAccessApi organizationAccess;

    @Autowired
    OrganizationDirectoryApi directory;

    long orgId;
    long otherOrgId;

    @BeforeEach
    void setUp() {
        orgId = TestOrganizations.create(organizations, settings, "Catalog Bakery")
                .getId();
        otherOrgId = TestOrganizations.create(organizations, settings, "Other Catalog Bakery")
                .getId();
    }

    private static void assertCheckViolated(ThrowingCallable insert, String constraint) {
        assertThatThrownBy(insert)
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("Check constraint '" + constraint + "' is violated");
    }

    private static final String STD = ", created_at, created_by, updated_at, updated_by";
    private static final String NOW = ", UTC_TIMESTAMP(6), 'SYSTEM', UTC_TIMESTAMP(6), 'SYSTEM'";

    @Test
    void checksAreCaseSensitiveAndEnforceFormats() {
        TestCatalog.Item item = catalog.item(orgId, "Checks", true);
        long hsn = item.hsnCode().getId();
        long product = item.product().getId();
        long variant = item.variant().getId();

        assertCheckViolated(
                () -> jdbc.update("INSERT INTO hsn_code (organization_id, code, description" + STD + ") VALUES ("
                        + orgId + ", '19A5', 'x'" + NOW + ")"),
                "ck_hsn_code_code_format");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO product_variant (organization_id, product_id, sku, name" + STD
                        + ") VALUES (" + orgId + ", " + product + ", 'cake-1', 'x'" + NOW + ")"),
                "ck_product_variant_sku_format");
        assertCheckViolated(
                () -> jdbc.update("UPDATE product SET food_type = 'veg' WHERE id = ?", product),
                "ck_product_food_type");
        assertCheckViolated(
                () -> jdbc.update("UPDATE product SET storage_type = 'Frozen' WHERE id = ?", product),
                "ck_product_storage_type");
        assertCheckViolated(
                () -> jdbc.update("UPDATE product SET default_shelf_life_hours = 0 WHERE id = ?", product),
                "ck_product_shelf_life");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO product_allergen (product_id, allergen) VALUES (?, 'milk')", product),
                "ck_product_allergen_allergen");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO gst_rate (organization_id, hsn_code_id, rate, effective_from" + STD
                        + ") VALUES (" + orgId + ", " + hsn + ", 100.00, '2030-01-01'" + NOW + ")"),
                "ck_gst_rate_rate");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO gst_rate (organization_id, hsn_code_id, rate, effective_from,"
                        + " effective_to" + STD + ") VALUES (" + orgId + ", " + hsn
                        + ", 5.00, '2030-01-01', '2030-01-01'" + NOW + ")"),
                "ck_gst_rate_period");
        assertCheckViolated(() -> insertPrice(variant, "0.00", "NULL"), "ck_variant_price_amount");
        assertCheckViolated(
                () -> insertPrice(
                        variant,
                        "10.00",
                        String.valueOf(TestOrganizations.createBranch(branches, orgId, "ANN", "Anna Nagar")
                                .getId())),
                "ck_variant_price_no_branch_override");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO variant_cost (organization_id, variant_id, amount, effective_from" + STD
                        + ") VALUES (" + orgId + ", " + variant + ", -0.01, '2030-01-01'" + NOW + ")"),
                "ck_variant_cost_amount");
        assertCheckViolated(
                () -> jdbc.update("INSERT INTO product_image (organization_id, product_id, storage_key,"
                        + " content_type, size_bytes, width, height, created_at, created_by) VALUES (" + orgId + ", "
                        + product
                        + ", '../../etc/passwd', 'image/jpeg', 1, 1, 1, UTC_TIMESTAMP(6), 'SYSTEM')"),
                "ck_product_image_storage_key");
        assertCheckViolated(
                () -> jdbc.update(
                        "INSERT INTO product_image (organization_id, product_id, storage_key,"
                                + " content_type, size_bytes, width, height, created_at, created_by) VALUES (" + orgId
                                + ", " + product
                                + ", '0123456789abcdef0123456789abcdef.jpg', 'image/gif', 1, 1, 1, UTC_TIMESTAMP(6), 'SYSTEM')"),
                "ck_product_image_content_type");
    }

    @Test
    void uniqueKeysIncludingDuplicatePeriodStarts() {
        TestCatalog.Item item = catalog.item(orgId, "Unique", true);
        long variant = item.variant().getId();
        assertThatThrownBy(() -> insertPrice(variant, "120.00", "NULL", "'2026-01-01 00:00:00'"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_variant_price_variant_id_effective_from");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO product_variant (organization_id, product_id, sku, name" + STD
                        + ") VALUES (" + orgId + ", " + item.product().getId() + ", '"
                        + item.variant().getSku() + "', 'Other'"
                        + NOW + ")"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_product_variant_organization_id_sku");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO category (organization_id, name" + STD + ") VALUES (" + orgId
                        + ", '" + item.category().getName().toLowerCase() + "'" + NOW + ")"))
                .as("category names are unique regardless of case")
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("uk_category_organization_id_name");
    }

    @Test
    void compositeForeignKeysRejectCrossOrganizationReferences() {
        TestCatalog.Item mine = catalog.item(orgId, "Mine", true);
        TestCatalog.Item theirs = catalog.item(otherOrgId, "Theirs", true);
        long theirBranch = TestOrganizations.createBranch(branches, otherOrgId, "TNG", "T. Nagar")
                .getId();

        assertThatThrownBy(() -> jdbc.update(
                        "UPDATE product SET category_id = ? WHERE id = ?",
                        theirs.category().getId(),
                        mine.product().getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_product_org_category");
        assertThatThrownBy(() -> jdbc.update("INSERT INTO branch_variant_availability (organization_id, branch_id,"
                        + " variant_id" + STD + ") VALUES (" + orgId + ", " + theirBranch + ", "
                        + mine.variant().getId() + NOW + ")"))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_branch_variant_availability_org_branch");
        assertThatThrownBy(() -> insertPriceFor(orgId, theirs.variant().getId()))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("fk_variant_price_org_variant");
    }

    @Test
    void entitiesRoundTripAndPointInTimeLookups() {
        TestCatalog.Item item = catalog.item(orgId, "Roundtrip", true);
        long variant = item.variant().getId();
        Instant change = Instant.parse("2026-06-01T03:30:00Z");
        tx.executeWithoutResult(s -> {
            VariantPrice first = prices.findAllByOrganizationIdAndVariantIdOrderByEffectiveFromDesc(orgId, variant)
                    .getFirst();
            first.closeAt(change);
            prices.save(VariantPrice.open(orgId, variant, new BigDecimal("120.00"), change));
            costs.save(VariantCost.open(orgId, variant, new BigDecimal("40.00"), change));
        });

        assertThat(prices.findInForceAt(orgId, variant, change.minusNanos(1000))
                        .orElseThrow()
                        .getAmount())
                .as("before the change")
                .isEqualByComparingTo("100.00");
        assertThat(prices.findInForceAt(orgId, variant, change).orElseThrow().getAmount())
                .as("at the change")
                .isEqualByComparingTo("120.00");
        assertThat(prices.findInForceAt(orgId, variant, change.plusSeconds(86_400))
                        .orElseThrow()
                        .getAmount())
                .as("after the change")
                .isEqualByComparingTo("120.00");
        assertThat(prices.findInForceAt(orgId, variant, Instant.parse("2025-12-31T23:59:59Z")))
                .as("before any price")
                .isEmpty();
        assertThat(prices.findInForceAt(otherOrgId, variant, change))
                .as("other organization")
                .isEmpty();
        assertThat(costs.findInForceAt(orgId, variant, change).orElseThrow().getAmount())
                .isEqualByComparingTo("40.00");
        assertThat(rates.findInForceOn(orgId, item.hsnCode().getId(), LocalDate.of(2026, 12, 8))
                        .orElseThrow()
                        .getRate())
                .isEqualByComparingTo("5.00");

        Product loaded = tx.execute(
                s -> products.findByIdAndOrganizationId(item.product().getId(), orgId)
                        .orElseThrow());
        assertThat(loaded.getAllergens()).containsExactly(Allergen.GLUTEN);
        assertThat(loaded.getCreatedBy()).isEqualTo("SYSTEM");
    }

    @Test
    void organizationAccessAndDirectory() {
        Organization inactive = TestOrganizations.create(organizations, settings, "Closed Catalog Bakery");
        inactive.deactivate();
        organizations.save(inactive);
        TestOrganizations.createBranch(branches, orgId, "VEL", "Velachery");

        organizationAccess.requireActive(orgId);
        assertThatThrownBy(() -> organizationAccess.requireActive(inactive.getId()))
                .isInstanceOf(BakeFlowException.class)
                .hasMessageContaining("inactive");
        assertThatThrownBy(() -> organizationAccess.requireActive(99_999_999L)).isInstanceOf(BakeFlowException.class);
        assertThat(directory.findByDisplayName("Test Bakery"))
                .map(OrganizationDirectoryApi.OrganizationRef::id)
                .contains(1L);
        assertThat(directory.branchesOf(orgId))
                .extracting(OrganizationDirectoryApi.BranchRef::code)
                .containsExactly("VEL");
    }

    private int insertPrice(long variant, String amount, String branchSql) {
        return insertPrice(variant, amount, branchSql, "'2031-01-01 00:00:00'");
    }

    private int insertPrice(long variant, String amount, String branchSql, String fromSql) {
        return jdbc.update("INSERT INTO variant_price (organization_id, variant_id, branch_id, amount, effective_from"
                + STD + ") VALUES (" + orgId + ", " + variant + ", " + branchSql + ", " + amount + ", " + fromSql + NOW
                + ")");
    }

    private int insertPriceFor(long organizationId, long variant) {
        return jdbc.update("INSERT INTO variant_price (organization_id, variant_id, amount, effective_from" + STD
                + ") VALUES (" + organizationId + ", " + variant + ", 10.00, '2031-01-01 00:00:00'" + NOW + ")");
    }
}
