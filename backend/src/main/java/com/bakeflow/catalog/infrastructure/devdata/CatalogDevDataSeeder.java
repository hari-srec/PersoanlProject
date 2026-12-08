package com.bakeflow.catalog.infrastructure.devdata;

import com.bakeflow.auth.AuthenticatedStaff;
import com.bakeflow.catalog.FoodType;
import com.bakeflow.catalog.StorageType;
import com.bakeflow.catalog.api.dto.AvailabilityRequest;
import com.bakeflow.catalog.api.dto.CategoryRequest;
import com.bakeflow.catalog.api.dto.CostRequest;
import com.bakeflow.catalog.api.dto.HsnCodeCreateRequest;
import com.bakeflow.catalog.api.dto.PriceRequest;
import com.bakeflow.catalog.api.dto.ProductRequest;
import com.bakeflow.catalog.api.dto.ProductResponse;
import com.bakeflow.catalog.api.dto.VariantCreateRequest;
import com.bakeflow.catalog.api.dto.VariantResponse;
import com.bakeflow.catalog.application.BranchCatalogService;
import com.bakeflow.catalog.application.CategoryService;
import com.bakeflow.catalog.application.PricingService;
import com.bakeflow.catalog.application.ProductService;
import com.bakeflow.catalog.application.TaxService;
import com.bakeflow.catalog.domain.Allergen;
import com.bakeflow.organization.OrganizationDirectoryApi;
import com.bakeflow.organization.OrganizationDirectoryApi.BranchRef;
import com.bakeflow.shared.time.BusinessTime;
import java.math.BigDecimal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * <b>{@code dev} profile only</b> (ADR-052): a realistic Chennai bakery catalog for Chennai Delights Bakery, created
 * through the application services (rules and audit apply; audit actor {@code SYSTEM}). Idempotent: does nothing when
 * the organization already has categories.
 *
 * <p><b>The HSN codes and GST rates below are PLACEHOLDERS for development only.</b> They are not real HSN codes or
 * tax rates; the owner confirms the real ones with an accountant (AS-05, ADR-006).
 */
@Component
@Profile("dev")
@Order(CatalogDevDataSeeder.ORDER)
class CatalogDevDataSeeder implements ApplicationRunner {

    /** After the organization seeder, before the inventory seeder (3.4). */
    static final int ORDER = Ordered.LOWEST_PRECEDENCE - 50;

    static final String ORGANIZATION = "Chennai Delights Bakery";
    static final String PLACEHOLDER = "PLACEHOLDER – not a real HSN code or rate; confirm with your accountant";

    private static final Logger log = LoggerFactory.getLogger(CatalogDevDataSeeder.class);

    private final OrganizationDirectoryApi directory;
    private final CategoryService categories;
    private final TaxService tax;
    private final ProductService products;
    private final PricingService pricing;
    private final BranchCatalogService branchCatalog;
    private final Clock clock;

    @SuppressWarnings("java:S107")
    CatalogDevDataSeeder(
            OrganizationDirectoryApi directory,
            CategoryService categories,
            TaxService tax,
            ProductService products,
            PricingService pricing,
            BranchCatalogService branchCatalog,
            Clock clock) {
        this.directory = directory;
        this.categories = categories;
        this.tax = tax;
        this.products = products;
        this.pricing = pricing;
        this.branchCatalog = branchCatalog;
        this.clock = clock;
    }

    /** One sellable size: SKU, name, GST-inclusive price, standard cost. */
    record Size(String sku, String name, String price, String cost) {}

    /** A product of the sample catalog; {@code branches}: codes of the branches that sell it at the counter. */
    record Item(
            String category,
            String name,
            FoodType foodType,
            StorageType storage,
            int shelfLifeHours,
            boolean beverage,
            Set<Allergen> allergens,
            Set<String> branches,
            List<Size> sizes) {}

    static final List<String> CATEGORIES =
            List.of("Cakes", "Pastries", "Breads", "Cookies", "Puffs & Savouries", "Beverages");

    static final List<Item> ITEMS = List.of(
            cake(
                    "Black Forest Cake",
                    FoodType.EGG,
                    Set.of("ANN", "TNG", "VEL"),
                    new Size("CAKE-BF-500", "500 g", "450.00", "210.00"),
                    new Size("CAKE-BF-1000", "1 kg", "850.00", "400.00")),
            cake(
                    "Pineapple Cake",
                    FoodType.EGG,
                    Set.of("ANN", "TNG", "VEL"),
                    new Size("CAKE-PA-500", "500 g", "400.00", "185.00"),
                    new Size("CAKE-PA-1000", "1 kg", "750.00", "350.00")),
            cake(
                    "Eggless Chocolate Truffle Cake",
                    FoodType.VEG,
                    Set.of("ANN", "TNG"),
                    new Size("CAKE-CT-500", "500 g", "520.00", "245.00"),
                    new Size("CAKE-CT-1000", "1 kg", "980.00", "460.00")),
            new Item(
                    "Cakes",
                    "Plum Cake",
                    FoodType.EGG,
                    StorageType.AMBIENT,
                    336,
                    false,
                    Set.of(Allergen.GLUTEN, Allergen.EGG, Allergen.MILK, Allergen.TREE_NUTS),
                    Set.of("ANN", "TNG", "VEL"),
                    List.of(new Size("CAKE-PLUM-400", "400 g", "320.00", "140.00"))),
            pastry("Chocolate Pastry", "PAS-CHOC-1", "90.00", "38.00", Set.of("ANN", "TNG", "VEL")),
            pastry("Butterscotch Pastry", "PAS-BTS-1", "85.00", "36.00", Set.of("ANN", "TNG", "VEL")),
            pastry("Red Velvet Pastry", "PAS-RV-1", "110.00", "48.00", Set.of("ANN")),
            new Item(
                    "Breads",
                    "Milk Bread",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    72,
                    false,
                    Set.of(Allergen.GLUTEN, Allergen.MILK),
                    Set.of("ANN", "TNG", "VEL"),
                    List.of(new Size("BRD-MILK-400", "400 g", "45.00", "18.00"))),
            new Item(
                    "Breads",
                    "Whole Wheat Bread",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    72,
                    false,
                    Set.of(Allergen.GLUTEN),
                    Set.of("ANN", "TNG", "VEL"),
                    List.of(new Size("BRD-WW-400", "400 g", "55.00", "22.00"))),
            new Item(
                    "Breads",
                    "Pav",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    48,
                    false,
                    Set.of(Allergen.GLUTEN, Allergen.MILK),
                    Set.of("ANN", "TNG", "VEL"),
                    List.of(new Size("BRD-PAV-6", "Pack of 6", "40.00", "15.00"))),
            new Item(
                    "Cookies",
                    "Butter Cookies",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    720,
                    false,
                    Set.of(Allergen.GLUTEN, Allergen.MILK),
                    Set.of("ANN", "TNG"),
                    List.of(
                            new Size("CK-BTR-200", "200 g", "120.00", "50.00"),
                            new Size("CK-BTR-500", "500 g", "280.00", "118.00"))),
            new Item(
                    "Cookies",
                    "Coconut Cookies",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    720,
                    false,
                    Set.of(Allergen.GLUTEN, Allergen.MILK),
                    Set.of("ANN", "TNG"),
                    List.of(new Size("CK-COC-200", "200 g", "110.00", "45.00"))),
            new Item(
                    "Cookies",
                    "Osmania Biscuits",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    720,
                    false,
                    Set.of(Allergen.GLUTEN, Allergen.MILK),
                    Set.of("ANN", "TNG", "VEL"),
                    List.of(new Size("CK-OSM-250", "250 g", "130.00", "55.00"))),
            savoury("Veg Puff", FoodType.VEG, "PUF-VEG-1", "25.00", "10.00", Set.of(Allergen.GLUTEN)),
            savoury("Egg Puff", FoodType.EGG, "PUF-EGG-1", "30.00", "13.00", Set.of(Allergen.GLUTEN, Allergen.EGG)),
            savoury("Chicken Puff", FoodType.NON_VEG, "PUF-CHK-1", "40.00", "18.00", Set.of(Allergen.GLUTEN)),
            savoury("Samosa", FoodType.VEG, "SAV-SAM-1", "20.00", "8.00", Set.of(Allergen.GLUTEN)),
            new Item(
                    "Beverages",
                    "Filter Coffee",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    2,
                    true,
                    Set.of(Allergen.MILK),
                    Set.of("ANN", "TNG"),
                    List.of(new Size("BEV-FC-1", "Cup", "30.00", "9.00"))),
            new Item(
                    "Beverages",
                    "Masala Tea",
                    FoodType.VEG,
                    StorageType.AMBIENT,
                    2,
                    true,
                    Set.of(Allergen.MILK),
                    Set.of("ANN", "TNG"),
                    List.of(new Size("BEV-MT-1", "Cup", "20.00", "6.00"))));

    private static Item cake(String name, FoodType type, Set<String> branches, Size... sizes) {
        Set<Allergen> allergens = type == FoodType.EGG
                ? Set.of(Allergen.GLUTEN, Allergen.MILK, Allergen.EGG)
                : Set.of(Allergen.GLUTEN, Allergen.MILK);
        return new Item("Cakes", name, type, StorageType.CHILLED, 48, false, allergens, branches, List.of(sizes));
    }

    private static Item pastry(String name, String sku, String price, String cost, Set<String> branches) {
        return new Item(
                "Pastries",
                name,
                FoodType.EGG,
                StorageType.CHILLED,
                24,
                false,
                Set.of(Allergen.GLUTEN, Allergen.MILK, Allergen.EGG),
                branches,
                List.of(new Size(sku, "Piece", price, cost)));
    }

    private static Item savoury(
            String name, FoodType type, String sku, String price, String cost, Set<Allergen> allergens) {
        return new Item(
                "Puffs & Savouries",
                name,
                type,
                StorageType.AMBIENT,
                12,
                false,
                allergens,
                Set.of("ANN", "TNG", "VEL"),
                List.of(new Size(sku, "Piece", price, cost)));
    }

    @Override
    public void run(ApplicationArguments args) {
        Optional<OrganizationDirectoryApi.OrganizationRef> organization = directory.findByDisplayName(ORGANIZATION);
        if (organization.isEmpty()) {
            log.info("Dev catalog skipped: organization {} not found", ORGANIZATION);
            return;
        }
        AuthenticatedStaff admin = new AuthenticatedStaff(0, organization.get().id(), "ORG_ADMIN", 0, false);
        if (!categories.list(admin, null).isEmpty()) {
            log.info("Dev catalog already present; nothing to do");
            return;
        }
        Map<String, Long> categoryIds = new LinkedHashMap<>();
        for (String name : CATEGORIES) {
            categoryIds.put(
                    name,
                    categories
                            .create(admin, new CategoryRequest(name, null, null))
                            .id());
        }
        var today = BusinessTime.today(clock);
        long bakeryHsn = tax.create(
                        admin,
                        new HsnCodeCreateRequest(
                                "9901", "Bakery goods – " + PLACEHOLDER, new BigDecimal("5.00"), today))
                .id();
        long beverageHsn = tax.create(
                        admin,
                        new HsnCodeCreateRequest("9902", "Beverages – " + PLACEHOLDER, new BigDecimal("5.00"), today))
                .id();
        Map<String, Long> branches = new LinkedHashMap<>();
        for (BranchRef branch : directory.branchesOf(organization.get().id())) {
            branches.put(branch.code(), branch.id());
        }
        int variantCount = 0;
        for (Item item : ITEMS) {
            ProductResponse product = products.create(
                    admin,
                    new ProductRequest(
                            item.name(),
                            null,
                            categoryIds.get(item.category()),
                            item.beverage() ? beverageHsn : bakeryHsn,
                            item.foodType(),
                            item.storage(),
                            item.shelfLifeHours(),
                            List.copyOf(item.allergens()),
                            item.sizes().stream()
                                    .map(s -> new VariantCreateRequest(s.sku(), s.name()))
                                    .toList(),
                            null));
            for (VariantResponse variant : product.variants()) {
                Size size = item.sizes().stream()
                        .filter(s -> s.sku().equals(variant.sku()))
                        .findFirst()
                        .orElseThrow();
                pricing.schedulePrice(admin, variant.id(), new PriceRequest(new BigDecimal(size.price()), null));
                pricing.scheduleCost(admin, variant.id(), new CostRequest(new BigDecimal(size.cost()), null));
                for (String code : item.branches()) {
                    Long branchId = branches.get(code);
                    if (branchId != null) {
                        boolean online = !item.beverage() && !"VEL".equals(code);
                        branchCatalog.update(
                                admin, branchId, variant.id(), new AvailabilityRequest(true, online, 2, null));
                    }
                }
                variantCount++;
            }
        }
        log.info(
                "Dev catalog created: {} categories, {} products, {} variants (HSN codes and GST rates are PLACEHOLDERS)",
                CATEGORIES.size(),
                ITEMS.size(),
                variantCount);
    }
}
