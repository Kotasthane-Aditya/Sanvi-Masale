package com.sanvimasale.store.analytics;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.repository.RoleRepository;
import com.sanvimasale.store.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.security.jwt-secret=test-jwt-secret-for-local-tests-only-32-bytes-minimum",
                "app.security.jwt-issuer=test-issuer",
                "app.security.jwt-audience=test-audience",
                "app.security.access-token-ttl-seconds=900",
                "app.security.refresh-token-ttl-seconds=604800",
                "app.security.max-failed-login-attempts=100",
                "app.security.lockout-minutes=15",
                "app.security.login-rate-limit-per-minute=200",
                "app.security.refresh-rate-limit-per-minute=200",
                "app.security.trust-forwarded-headers=false",
                "app.security.trusted-proxy-ips=",
                "app.security.refresh-cookie-secure=false",
                "app.security.refresh-cookie-same-site=Lax",
                "app.security.bootstrap-admin-email=",
                "app.security.bootstrap-admin-password="
        })
class SalesAnalyticsIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private JdbcTemplate jdbc;

    private String productId;
    private String variantId;

    @Test
    void reportsSalesByPeriodInIndianTimeAndComparesPeriods() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "report-admin-" + tag + "@example.com";
        registerCustomerWithEmail(adminEmail);
        User adminUser = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(adminEmail).orElseThrow();
        adminUser.getRoles().add(roleRepository.findByCode("SUPER_ADMIN").orElseThrow());
        userRepository.saveAndFlush(adminUser);
        String admin = login(adminEmail);

        String categoryId = create(admin, "/api/v1/admin/catalog/categories", """
                {"name":"Report Cat %s","slug":"report-cat-%s","status":"ACTIVE","sortOrder":0}
                """.formatted(tag, tag));
        productId = create(admin, "/api/v1/admin/catalog/products", """
                {"name":"Report Product %s","slug":"report-product-%s","categoryId":"%s","gstRate":5,
                 "hsnCode":"0910","gstInclusive":true,"status":"DRAFT"}
                """.formatted(tag, tag, categoryId));
        variantId = create(admin, "/api/v1/admin/catalog/products/" + productId + "/variants", """
                {"sku":"REPORT-%s","title":"200 g","mrp":100.00,"sellingPrice":90.00,"status":"DRAFT"}
                """.formatted(tag.toUpperCase()));

        String emailA = "report-a-" + tag + "@example.com";
        String emailB = "report-b-" + tag + "@example.com";
        String customerToken = registerCustomerWithEmail(emailA);
        registerCustomerWithEmail(emailB);
        UUID a = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(emailA).orElseThrow().getId();
        UUID b = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(emailB).orElseThrow().getId();

        // Orders cannot be deleted, so each run writes into a past year nobody has used.
        int year;
        do {
            year = ThreadLocalRandom.current().nextInt(1950, 2000);
        } while (jdbc.queryForObject("SELECT COUNT(*) FROM orders WHERE placed_at >= make_date(?, 1, 1) AND placed_at < make_date(?, 1, 1)",
                Long.class, year - 1, year + 1) > 0);

        order(a, year, 3, 1, 10, 0, "DELIVERED", 100, 2);
        order(a, year, 3, 15, 12, 0, "PLACED", 200, 1);
        // Late on 31 March and just after midnight on 1 April, Indian time. Both are 31 March in UTC.
        order(b, year, 3, 31, 23, 30, "DELIVERED", 50, 5);
        order(a, year, 4, 1, 0, 30, "PLACED", 70, 1);
        order(b, year, 4, 2, 9, 0, "DELIVERED", 300, 3);
        order(b, year, 4, 3, 9, 0, "CANCELLED", 999, 9);

        String base = "/api/v1/admin/analytics/sales?from=" + year + "-03-01&to=" + year + "-04-30";
        JsonNode report = json(admin, base + "&granularity=MONTH");
        JsonNode summary = report.get("summary");
        assertThat(summary.get("sales").decimalValue()).isEqualByComparingTo("720");
        assertThat(summary.get("orders").asInt()).isEqualTo(5);
        assertThat(summary.get("units").asInt()).isEqualTo(12);
        assertThat(summary.get("averageOrderValue").decimalValue()).isEqualByComparingTo("144");
        assertThat(summary.get("customers").asInt()).isEqualTo(2);
        assertThat(summary.get("newCustomers").asInt()).isEqualTo(2);
        assertThat(summary.get("repeatCustomers").asInt()).isEqualTo(2);
        assertThat(summary.get("cancelledOrders").asInt()).isEqualTo(1);
        assertThat(summary.get("cancelledValue").decimalValue()).isEqualByComparingTo("999");
        assertThat(summary.get("collected").decimalValue()).isEqualByComparingTo("450");
        assertThat(summary.get("pending").decimalValue()).isEqualByComparingTo("270");
        assertThat(report.get("previous").isNull()).isTrue();
        assertThat(report.get("series")).hasSize(2);
        assertThat(report.get("series").get(0).get("sales").decimalValue()).isEqualByComparingTo("350");
        assertThat(report.get("series").get(0).get("newCustomers").asInt()).isEqualTo(2);
        assertThat(report.get("series").get(1).get("sales").decimalValue()).isEqualByComparingTo("370");
        assertThat(report.get("series").get(1).get("newCustomers").asInt()).isZero();
        assertThat(report.get("series").get(1).get("cancelledOrders").asInt()).isEqualTo(1);
        assertThat(report.get("series").get(1).get("categories").get("Report Cat " + tag).decimalValue())
                .isEqualByComparingTo("370");

        // Every grouping adds up to the same total.
        for (String granularity : List.of("DAY", "WEEK", "QUARTER", "YEAR")) {
            double total = 0;
            for (JsonNode point : json(admin, base + "&granularity=" + granularity).get("series")) {
                total += point.get("sales").asDouble();
            }
            assertThat(total).as(granularity).isEqualTo(720.0);
        }

        JsonNode april = json(admin, "/api/v1/admin/analytics/sales?granularity=WEEK&from=" + year + "-04-01&to=" + year
                + "-04-30&compareFrom=" + year + "-03-01&compareTo=" + year + "-03-31");
        assertThat(april.get("summary").get("sales").decimalValue()).isEqualByComparingTo("370");
        assertThat(april.get("previous").get("sales").decimalValue()).isEqualByComparingTo("350");
        assertThat(april.get("summary").get("returningCustomers").asInt()).isEqualTo(2);
        JsonNode product = null;
        for (JsonNode row : april.get("products")) {
            if (row.get("productId").asText().equals(productId)) product = row;
        }
        assertThat(product).isNotNull();
        assertThat(product.get("units").asInt()).isEqualTo(4);
        assertThat(product.get("previousUnits").asInt()).isEqualTo(8);
        assertThat(april.get("cities").get(0).get("city").asText()).isEqualTo("Pune");

        assertThat(request("GET", base, customerToken, null).statusCode()).isEqualTo(403);
        assertThat(request("GET", "/api/v1/admin/analytics/sales?from=2000-02-01&to=2000-01-01", admin, null)
                .statusCode()).isEqualTo(400);
        assertThat(request("GET", "/api/v1/admin/analytics/sales?from=1900-01-01&to=2000-01-01&granularity=DAY", admin, null)
                .statusCode()).isEqualTo(400);
    }

    private JsonNode json(String token, String path) throws Exception {
        HttpResponse<String> response = request("GET", path, token, null);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        return mapper.readTree(response.body());
    }

    private void order(UUID customer, int year, int month, int day, int hour, int minute, String status,
                       int total, int units) {
        UUID id = UUID.randomUUID();
        Timestamp placed = Timestamp.from(LocalDateTime.of(year, month, day, hour, minute)
                .atZone(ZoneId.of("Asia/Kolkata")).toInstant());
        String key = "report-" + id.toString().substring(0, 20);
        jdbc.update("""
                INSERT INTO orders (id, order_number, customer_id, status, subtotal, tax_total, shipping_total, grand_total,
                    shipping_method, payment_method, payment_status, shipping_address_snapshot, idempotency_key, placed_at)
                VALUES (?, ?, ?, ?, ?, 0, 0, ?, 'STANDARD', 'COD', ?, CAST('{"city":" pune "}' AS jsonb), ?, ?)""",
                id, key, customer, status, total, total, status.equals("DELIVERED") ? "PAID" : "PENDING", key, placed);
        jdbc.update("""
                INSERT INTO order_items (order_id, product_id, variant_id, sku_snapshot, name_snapshot, variant_title_snapshot,
                    quantity, unit_price, mrp_snapshot, taxable_value, tax_amount, discount_amount, line_total, gst_rate)
                VALUES (?, ?, ?, 'REPORT', 'Report Product', '200 g', ?, 1, 1, 0, 0, 0, ?, 5)""",
                id, UUID.fromString(productId), UUID.fromString(variantId), units, total);
    }

    private String registerCustomer(String prefix) throws Exception {
        String email = prefix + "+" + UUID.randomUUID() + "@example.com";
        return registerCustomerWithEmail(email);
    }

    private String registerCustomerWithEmail(String email) throws Exception {
        HttpResponse<String> res = request("POST", "/api/v1/auth/register", null, """
                {"email":"%s","password":"StrongPass1","firstName":"C","lastName":"T"}
                """.formatted(email));
        assertThat(res.statusCode()).isEqualTo(201);
        return mapper.readTree(res.body()).get("accessToken").asText();
    }

    private String login(String email) throws Exception {
        HttpResponse<String> res = request("POST", "/api/v1/auth/login", null, """
                {"email":"%s","password":"StrongPass1"}
                """.formatted(email));
        assertThat(res.statusCode()).isEqualTo(200);
        return mapper.readTree(res.body()).get("accessToken").asText();
    }

    private String create(String token, String path, String body) throws Exception {
        HttpResponse<String> res = request("POST", path, token, body);
        assertThat(res.statusCode()).isEqualTo(201);
        return mapper.readTree(res.body()).get("id").asText();
    }

    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) builder.header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
