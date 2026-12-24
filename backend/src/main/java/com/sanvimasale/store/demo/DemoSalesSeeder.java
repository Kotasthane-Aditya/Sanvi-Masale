package com.sanvimasale.store.demo;

import com.sanvimasale.store.config.AppProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Month;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/**
 * Writes two years of INVENTED order history so the sales analysis has something to show in a demo.
 * Every such order number starts with SAMPLE- and the admin portal says when a report includes them.
 * History is only delivered or cancelled orders, so it never touches stock.
 */
@Component
@Order(2)
@ConditionalOnProperty(name = {"app.demo.enabled", "app.demo.sales-history"}, havingValue = "true")
public class DemoSalesSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoSalesSeeder.class);
    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final int DAYS = 730;
    private static final int CUSTOMERS = 180;
    private static final BigDecimal DELIVERY_FEE = new BigDecimal("49.00");
    private static final BigDecimal FREE_DELIVERY_FROM = new BigDecimal("499.00");

    private record Variant(UUID id, UUID productId, String sku, String name, String title, BigDecimal mrp,
                           BigDecimal price, BigDecimal gstRate, String hsn, double popularity) {}

    private record Customer(UUID id, String name, String phone, String city, String postalCode) {}

    private static final String[] FIRST = {"Aarav", "Aditi", "Amol", "Anagha", "Ashwini", "Chinmay", "Deepa", "Gauri",
            "Harshad", "Isha", "Ketan", "Madhura", "Mandar", "Meera", "Neha", "Nikhil", "Pallavi", "Pranav", "Rahul",
            "Rohini", "Sagar", "Sneha", "Swapnil", "Tejas", "Vaishali", "Vikram"};
    private static final String[] LAST = {"Bhosale", "Chavan", "Deshmukh", "Deshpande", "Gaikwad", "Jadhav", "Joshi",
            "Kadam", "Kale", "Kulkarni", "More", "Patil", "Pawar", "Sawant", "Shinde"};
    /** City, PIN code and share of customers. */
    private static final Object[][] CITIES = {{"Pune", "411001", 34}, {"Mumbai", "400014", 21}, {"Nashik", "422001", 10},
            {"Nagpur", "440010", 8}, {"Kolhapur", "416001", 7}, {"Chhatrapati Sambhajinagar", "431001", 6},
            {"Satara", "415001", 5}, {"Solapur", "413001", 5}, {"Thane", "400601", 4}};
    /** How often orders arrive in each hour of the day, midnight first. */
    private static final int[] HOURS = {1, 0, 0, 0, 0, 1, 2, 4, 6, 9, 11, 10, 8, 6, 5, 5, 6, 7, 9, 11, 12, 10, 6, 3};

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final AppProperties app;
    private final JsonMapper mapper = JsonMapper.builder().build();

    public DemoSalesSeeder(JdbcTemplate jdbc, PasswordEncoder passwordEncoder, AppProperties app) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.app = app;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if ("production".equalsIgnoreCase(app.environment())) {
            throw new IllegalStateException("Sample sales history must never be written in production");
        }
        if (Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM orders WHERE order_number LIKE 'SAMPLE-%')", Boolean.class))) {
            return;
        }
        Random random = new Random(20260101);
        List<Variant> variants = variants();
        if (variants.isEmpty()) return;
        List<Customer> customers = customers(random);
        orders(random, variants, customers);
    }

    private List<Variant> variants() {
        Map<String, Double> popularity = Map.ofEntries(Map.entry("kanda-lasun-masala", 10.0), Map.entry("goda-masala", 9.0),
                Map.entry("turmeric-powder", 8.0), Map.entry("swad-chilli-powder", 8.0), Map.entry("kala-masala", 7.0),
                Map.entry("coriander-powder", 6.0), Map.entry("garam-masala", 6.0), Map.entry("kashmiri-mirchi-powder", 5.0),
                Map.entry("pav-bhaji-masala", 5.0), Map.entry("chicken-masala", 5.0), Map.entry("mutton-masala", 3.5),
                Map.entry("sambar-masala", 3.0), Map.entry("byadgi-mirchi-powder", 3.0), Map.entry("biryani-masala", 3.0),
                Map.entry("chhole-masala", 2.0), Map.entry("chaat-masala", 2.0), Map.entry("kitchen-king-masala", 1.5),
                Map.entry("yesur-masala", 1.0));
        return jdbc.query("""
                SELECT v.id, v.product_id, v.sku, p.name, v.title, v.mrp, v.selling_price, p.gst_rate, p.hsn_code, p.slug
                FROM product_variants v JOIN products p ON p.id = v.product_id
                WHERE v.deleted_at IS NULL AND p.deleted_at IS NULL AND p.brand = 'Sanvi Masale'
                ORDER BY p.slug, v.sku""", (rs, n) -> new Variant(rs.getObject("id", UUID.class),
                rs.getObject("product_id", UUID.class), rs.getString("sku"), rs.getString("name"), rs.getString("title"),
                money(rs.getBigDecimal("mrp")), money(rs.getBigDecimal("selling_price")), rs.getBigDecimal("gst_rate"),
                rs.getString("hsn_code"),
                // The larger of two packs sells about half as often.
                popularity.getOrDefault(rs.getString("slug"), 2.0) * (rs.getString("sku").endsWith("-500") ? 0.5 : 1.0)));
    }

    private List<Customer> customers(Random random) {
        UUID role = jdbc.queryForObject("SELECT id FROM roles WHERE code = 'CUSTOMER'", UUID.class);
        // Disabled accounts with a random password: they exist only to own sample orders.
        String hash = passwordEncoder.encode(UUID.randomUUID().toString());
        List<Customer> customers = new ArrayList<>();
        for (int i = 1; i <= CUSTOMERS; i++) {
            UUID id = UUID.randomUUID();
            String first = FIRST[random.nextInt(FIRST.length)];
            String last = LAST[random.nextInt(LAST.length)];
            int pick = random.nextInt(100);
            Object[] city = CITIES[0];
            for (Object[] candidate : CITIES) {
                if ((pick -= (int) candidate[2]) < 0) {
                    city = candidate;
                    break;
                }
            }
            jdbc.update("""
                    INSERT INTO users (id, email, password_hash, first_name, last_name, status) VALUES (?, ?, ?, ?, ?, 'DISABLED')
                    """, id, "sample%03d@sample.sanvi.local".formatted(i), hash, first, last);
            jdbc.update("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)", id, role);
            customers.add(new Customer(id, first + " " + last, "90000%05d".formatted(i),
                    (String) city[0], (String) city[1]));
        }
        return customers;
    }

    private void orders(Random random, List<Variant> variants, List<Customer> customers) {
        double totalPopularity = variants.stream().mapToDouble(Variant::popularity).sum();
        LocalDate today = LocalDate.now(ZONE);
        List<Object[]> orderRows = new ArrayList<>();
        List<Object[]> itemRows = new ArrayList<>();
        List<Object[]> historyRows = new ArrayList<>();
        int number = 0;

        for (int day = 0; day < DAYS; day++) {
            LocalDate date = today.minusDays(DAYS - day);
            double growth = (double) day / DAYS;
            double expected = (1.6 + 4.2 * growth) * season(date.getMonth())
                    * (date.getDayOfWeek().getValue() >= 6 ? 1.3 : 1.0);
            int count = (int) Math.round(expected * (0.55 + random.nextDouble() * 0.9));
            // The customer base grows over time, and early customers keep coming back.
            int known = 25 + (int) ((customers.size() - 25) * growth);

            for (int n = 0; n < count; n++) {
                Customer customer = customers.get((int) (Math.pow(random.nextDouble(), 1.5) * known));
                Instant placed = date.atTime(hour(random), random.nextInt(60), random.nextInt(60)).atZone(ZONE).toInstant();
                UUID orderId = UUID.randomUUID();

                Map<Variant, Integer> basket = new LinkedHashMap<>();
                int lines = 1 + (int) (Math.pow(random.nextDouble(), 1.7) * 5);
                for (int i = 0; i < lines; i++) {
                    double pick = random.nextDouble() * totalPopularity;
                    Variant chosen = variants.getLast();
                    for (Variant candidate : variants) {
                        if ((pick -= candidate.popularity()) < 0) {
                            chosen = candidate;
                            break;
                        }
                    }
                    basket.merge(chosen, random.nextInt(10) < 8 ? 1 : 2, Integer::sum);
                }

                BigDecimal mrpTotal = BigDecimal.ZERO;
                BigDecimal selling = BigDecimal.ZERO;
                BigDecimal tax = BigDecimal.ZERO;
                for (var line : basket.entrySet()) {
                    Variant v = line.getKey();
                    BigDecimal quantity = BigDecimal.valueOf(line.getValue());
                    BigDecimal lineTotal = v.price().multiply(quantity);
                    // Prices include GST.
                    BigDecimal taxable = lineTotal.multiply(BigDecimal.valueOf(100))
                            .divide(BigDecimal.valueOf(100).add(v.gstRate()), 2, RoundingMode.HALF_UP);
                    mrpTotal = mrpTotal.add(v.mrp().multiply(quantity));
                    selling = selling.add(lineTotal);
                    tax = tax.add(lineTotal.subtract(taxable));
                    itemRows.add(new Object[]{orderId, v.productId(), v.id(), v.sku(), v.name(), v.title(), line.getValue(),
                            v.price(), v.mrp(), taxable, lineTotal.subtract(taxable),
                            v.mrp().subtract(v.price()).multiply(quantity), lineTotal, v.gstRate(), v.hsn()});
                }

                BigDecimal delivery = selling.compareTo(FREE_DELIVERY_FROM) >= 0 ? BigDecimal.ZERO : DELIVERY_FEE;
                boolean cancelled = random.nextInt(100) < 6;
                // Recent days are included, but nothing can be delivered in the future.
                Instant closed = placed.plusSeconds(3600L * (cancelled ? 1 + random.nextInt(8) : 20 + random.nextInt(75)));
                if (closed.isAfter(Instant.now())) closed = Instant.now();
                String status = cancelled ? "CANCELLED" : "DELIVERED";
                number++;
                orderRows.add(new Object[]{orderId, "SAMPLE-%06d".formatted(number), customer.id(), status, mrpTotal,
                        mrpTotal.subtract(selling), tax, delivery, selling.add(delivery), cancelled ? "PENDING" : "PAID",
                        address(customer), "sample-%06d".formatted(number), Timestamp.from(placed),
                        Timestamp.from(placed), Timestamp.from(closed)});
                historyRows.add(new Object[]{orderId, null, "PLACED", "CUSTOMER", "Sample order", Timestamp.from(placed)});
                historyRows.add(new Object[]{orderId, "PLACED", status, cancelled ? "ADMIN" : "WAREHOUSE",
                        cancelled ? "Sample cancellation" : "Sample delivery", Timestamp.from(closed)});
            }
        }

        jdbc.batchUpdate("""
                INSERT INTO orders (id, order_number, customer_id, status, subtotal, discount_total, tax_total, shipping_total,
                    grand_total, shipping_method, payment_method, payment_status, shipping_address_snapshot, idempotency_key,
                    placed_at, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'STANDARD', 'COD', ?, CAST(? AS jsonb), ?, ?, ?, ?)""", orderRows);
        jdbc.batchUpdate("""
                INSERT INTO order_items (order_id, product_id, variant_id, sku_snapshot, name_snapshot, variant_title_snapshot,
                    quantity, unit_price, mrp_snapshot, taxable_value, tax_amount, discount_amount, line_total, gst_rate, hsn_code)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)""", itemRows);
        jdbc.batchUpdate("""
                INSERT INTO order_status_history (order_id, from_status, to_status, actor_type, reason, created_at)
                VALUES (?, ?, ?, ?, ?, ?)""", historyRows);
        // A customer account is as old as its first order.
        jdbc.update("""
                UPDATE users u SET created_at = f.first_at, updated_at = f.first_at
                FROM (SELECT customer_id, MIN(placed_at) AS first_at FROM orders GROUP BY customer_id) f
                WHERE u.id = f.customer_id AND u.email LIKE '%@sample.sanvi.local'""");
        log.info("Wrote {} SAMPLE orders of invented sales history", orderRows.size());
    }

    private String address(Customer customer) {
        return mapper.writeValueAsString(Map.of("label", "Home", "fullName", customer.name(), "phone", customer.phone(),
                "line1", "Sample address", "city", customer.city(), "state", "Maharashtra",
                "postalCode", customer.postalCode(), "country", "IN"));
    }

    /** Summer is masala-making season and the festivals fall in October and November. */
    private static double season(Month month) {
        return switch (month) {
            case MARCH, MAY -> 1.35;
            case APRIL -> 1.5;
            case OCTOBER -> 1.45;
            case NOVEMBER -> 1.35;
            case JUNE, JULY -> 0.8;
            default -> 1.0;
        };
    }

    private static int hour(Random random) {
        int total = 0;
        for (int weight : HOURS) total += weight;
        int pick = random.nextInt(total);
        for (int hour = 0; hour < HOURS.length; hour++) {
            if ((pick -= HOURS[hour]) < 0) return hour;
        }
        return 12;
    }

    private static BigDecimal money(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
