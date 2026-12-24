package com.sanvimasale.store.demo;

import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.entity.UserStatus;
import com.sanvimasale.store.auth.repository.RoleRepository;
import com.sanvimasale.store.auth.repository.UserRepository;
import com.sanvimasale.store.catalog.entity.CatalogStatus;
import com.sanvimasale.store.catalog.entity.Category;
import com.sanvimasale.store.catalog.entity.CategoryStatus;
import com.sanvimasale.store.catalog.entity.Product;
import com.sanvimasale.store.catalog.entity.ProductImage;
import com.sanvimasale.store.catalog.entity.ProductVariant;
import com.sanvimasale.store.catalog.repository.CategoryRepository;
import com.sanvimasale.store.catalog.repository.ProductImageRepository;
import com.sanvimasale.store.catalog.repository.ProductRepository;
import com.sanvimasale.store.catalog.repository.ProductVariantRepository;
import com.sanvimasale.store.config.AppProperties;
import com.sanvimasale.store.inventory.InventoryRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the Sanvi Masale catalog and three demo logins into an empty database.
 * Product names and pack sizes come from the client's posters. Prices, stock levels and GST
 * classification are SAMPLE values that the business owner must confirm.
 */
@Component
@Order(1)
@ConditionalOnProperty(name = "app.demo.enabled", havingValue = "true")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);
    private static final String FIRST_CATEGORY = "maharashtrian-masale";

    /** One pack size: weight, MRP and selling price in rupees. */
    private record Pack(int grams, int mrp, int price) {}

    private record Item(String slug, String name, String marathiName, String hsn, String description, List<Pack> packs) {}

    private record Group(String slug, String name, String description, List<Item> items) {}

    private final UserRepository users;
    private final RoleRepository roles;
    private final CategoryRepository categories;
    private final ProductRepository products;
    private final ProductVariantRepository variants;
    private final ProductImageRepository images;
    private final InventoryRepository inventory;
    private final PasswordEncoder passwordEncoder;
    private final DemoProperties properties;
    private final AppProperties app;

    public DemoDataSeeder(UserRepository users, RoleRepository roles, CategoryRepository categories,
                          ProductRepository products, ProductVariantRepository variants,
                          ProductImageRepository images, InventoryRepository inventory,
                          PasswordEncoder passwordEncoder, DemoProperties properties, AppProperties app) {
        this.users = users;
        this.roles = roles;
        this.categories = categories;
        this.products = products;
        this.variants = variants;
        this.images = images;
        this.inventory = inventory;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.app = app;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if ("production".equalsIgnoreCase(app.environment())) {
            throw new IllegalStateException("DEMO_MODE must not be enabled in production");
        }
        if (properties.password() == null || properties.password().length() < 8) {
            throw new IllegalStateException("DEMO_PASSWORD (at least 8 characters) is required when DEMO_MODE=true");
        }
        user("admin@sanvi.local", "Sanvi", "Admin", "SUPER_ADMIN");
        user("warehouse@sanvi.local", "Sanvi", "Warehouse", "WAREHOUSE_MANAGER");
        user("customer@sanvi.local", "Demo", "Customer", "CUSTOMER");
        if (categories.existsBySlugAndDeletedAtIsNull(FIRST_CATEGORY)) {
            return;
        }
        int order = 0;
        for (Group group : catalog()) {
            Category category = new Category();
            category.setName(group.name());
            category.setSlug(group.slug());
            category.setDescription(group.description());
            category.setStatus(CategoryStatus.ACTIVE);
            category.setSortOrder(order++);
            category = categories.save(category);
            for (Item item : group.items()) {
                product(category, item);
            }
        }
        log.info("Demo catalog loaded");
    }

    private void user(String email, String firstName, String lastName, String roleCode) {
        if (users.existsByEmailIgnoreCase(email)) return;
        Role role = roles.findByCode(roleCode).orElseThrow();
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(properties.password()));
        user.setFirstName(firstName);
        user.setLastName(lastName);
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordChangedAt(Instant.now());
        user.setRoles(new HashSet<>(List.of(role)));
        users.save(user);
    }

    private void product(Category category, Item item) {
        Product product = new Product();
        product.setCategoryId(category.getId());
        product.setName(item.name());
        product.setSlug(item.slug());
        product.setDescription(item.description());
        product.setBrand("Sanvi Masale");
        product.setStatus(CatalogStatus.ACTIVE);
        product.setGstRate(new BigDecimal("5"));
        product.setHsnCode(item.hsn());
        product.setGstInclusive(true);
        Map<String, Object> specifications = new LinkedHashMap<>();
        specifications.put("marathiName", item.marathiName());
        product.setSpecifications(specifications);
        product = products.save(product);

        ProductImage image = new ProductImage();
        image.setProductId(product.getId());
        image.setUrl("/media/products/" + item.slug() + ".webp");
        image.setAltText(item.name() + " pack");
        images.save(image);

        for (Pack pack : item.packs()) {
            ProductVariant variant = new ProductVariant();
            variant.setProductId(product.getId());
            variant.setSku("SAN-" + item.slug().replaceAll("-(masala|powder)$", "").toUpperCase() + "-" + pack.grams());
            variant.setTitle(pack.grams() + " g");
            variant.setAttributes(Map.of("weight", pack.grams() + " g"));
            variant.setMrp(BigDecimal.valueOf(pack.mrp()));
            variant.setSellingPrice(BigDecimal.valueOf(pack.price()));
            variant.setCurrency("INR");
            variant.setStatus(CatalogStatus.ACTIVE);
            variant = variants.saveAndFlush(variant);
            inventory.receive(variant.getId(), 50);
            inventory.recordMovement(variant.getId(), "RECEIPT", 50, null, "Demo opening stock", null);
        }
    }

    private static List<Group> catalog() {
        return List.of(
                new Group(FIRST_CATEGORY, "Maharashtrian Masale", "अस्सल महाराष्ट्रीयन चवीष्ट मसाले", List.of(
                        item("goda-masala", "Goda Masala", "गोडा मसाला", "0910",
                                "The classic Maharashtrian spice blend for amti, bhaji and masale bhat.", pack(200, 160, 145)),
                        item("kala-masala", "Sp. Gharguti Kala Masala", "काळा मसाला", "0910",
                                "Home-style black masala for rich, dark curries and usal.", pack(200, 170, 155)),
                        item("kanda-lasun-masala", "Kanda Lasun Masala", "कांदा लसूण मसाला", "0910",
                                "Onion and garlic chilli masala for everyday Maharashtrian cooking.",
                                pack(200, 140, 125), pack(500, 330, 299)),
                        item("yesur-masala", "Yesur Masala", "येसूर मसाला", "0910",
                                "Traditional Yesur masala for a quick, flavourful amti.",
                                pack(200, 130, 115), pack(500, 300, 275)))),
                new Group("powders", "Powders", "पावडर", List.of(
                        item("swad-chilli-powder", "Swad Chilli Powder", "स्वाद मिरची पावडर", "0904",
                                "Stemless chilli powder for colour and heat.", pack(200, 110, 99), pack(500, 260, 235)),
                        item("coriander-powder", "Coriander Powder", "धना पावडर", "0909",
                                "Ground coriander for gravies and everyday vegetables.", pack(200, 80, 70), pack(500, 180, 165)),
                        item("turmeric-powder", "Turmeric Powder", "हळद पावडर", "0910",
                                "Bright turmeric powder for daily cooking.", pack(200, 90, 80), pack(500, 210, 190)),
                        item("byadgi-mirchi-powder", "Byadgi Mirchi Powder", "बेडगी मिरची पावडर", "0904",
                                "Stemless Byadgi chilli powder with deep red colour.", pack(200, 140, 125)),
                        item("kashmiri-mirchi-powder", "Kashmiri Mirchi Powder", "काश्मिरी मिरची पावडर", "0904",
                                "Stemless Kashmiri chilli powder: rich colour, mild heat.",
                                pack(100, 95, 85), pack(500, 440, 399)))),
                new Group("mix-masale", "Mix Masale", "मिक्स मसाले", List.of(
                        mix("garam-masala", "Garam Masala", "गरम मसाला", "A warm finishing blend for curries and rice."),
                        mix("chaat-masala", "Chaat Masala", "चाट मसाला", "Tangy seasoning for chaat, fruit and snacks."),
                        mix("chhole-masala", "Chhole Masala", "छोले मसाला", "For full-bodied chhole."),
                        mix("pav-bhaji-masala", "Pav Bhaji Masala", "पावभाजी मसाला", "Street-style pav bhaji at home."),
                        mix("sambar-masala", "Sambar Masala", "सांबर मसाला", "For aromatic sambar."),
                        mix("kitchen-king-masala", "Kitchen King Masala", "किचन किंग मसाला", "An all-purpose blend for vegetables and paneer."),
                        mix("biryani-masala", "Biryani Masala", "बिर्याणी मसाला", "Fragrant blend for biryani and pulao."),
                        mix("chicken-masala", "Chicken Masala", "चिकन मसाला", "For chicken curry and dry chicken."),
                        mix("mutton-masala", "Mutton Masala", "मटण मसाला", "For slow-cooked mutton."))));
    }

    private static Pack pack(int grams, int mrp, int price) {
        return new Pack(grams, mrp, price);
    }

    private static Item item(String slug, String name, String marathiName, String hsn, String description, Pack... packs) {
        return new Item(slug, name, marathiName, hsn, description, List.of(packs));
    }

    private static Item mix(String slug, String name, String marathiName, String description) {
        return item(slug, name, marathiName, "0910", description, pack(100, 75, 68), pack(200, 140, 126));
    }
}
