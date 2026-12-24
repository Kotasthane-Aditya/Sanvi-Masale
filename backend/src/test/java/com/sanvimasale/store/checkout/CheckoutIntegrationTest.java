package com.sanvimasale.store.checkout;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanvimasale.store.auth.entity.AuditLog;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.repository.AuditLogRepository;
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
import java.util.List;
import java.util.UUID;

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
                "app.security.bootstrap-admin-password=",
                "app.checkout.cod-enabled=true"
        })
class CheckoutIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;
    @Autowired private AuditLogRepository auditLogRepository;
    @Autowired private JdbcTemplate jdbcTemplate;

    @Test
    void checkoutProducesImmutableOrderSnapshotWithServerSideTotalsAndIdempotency() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "co-admin-" + tag + "+" + UUID.randomUUID() + "@example.com";
        registerWithEmail(adminEmail);
        User adminUser = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(adminEmail).orElseThrow();
        adminUser.getRoles().add(roleRepository.findByCode("SUPER_ADMIN").orElseThrow());
        userRepository.saveAndFlush(adminUser);
        String admin = login(adminEmail);
        String customer = register("co-cust-" + tag);
        String other = register("co-other-" + tag);

        assertThat(request("GET", "/api/v1/checkout/options", null, null).statusCode()).isIn(401, 403);
        JsonNode options = mapper.readTree(request("GET", "/api/v1/checkout/options", customer, null).body());
        assertThat(options.get("paymentMethods").get(0).asText()).isEqualTo("COD");
        assertThat(options.get("flatShippingFee").decimalValue()).isEqualByComparingTo("99.00");

        String categoryId = create(admin, "/api/v1/admin/catalog/categories", """
                {"name":"Checkout Cat %s","slug":"co-cat-%s","status":"ACTIVE","sortOrder":0}
                """.formatted(tag, tag));
        String productId = create(admin, "/api/v1/admin/catalog/products", """
                {"name":"Checkout Chair %s","slug":"co-chair-%s","categoryId":"%s","gstRate":18,
                 "hsnCode":"940360","gstInclusive":true,"status":"DRAFT"}
                """.formatted(tag, tag, categoryId));
        String sku = "CO-" + tag.toUpperCase();
        String variantId = create(admin, "/api/v1/admin/catalog/products/" + productId + "/variants", """
                {"sku":"%s","title":"Teak","mrp":1500.00,"sellingPrice":1180.00,"status":"DRAFT"}
                """.formatted(sku));
        assertThat(request("POST", "/api/v1/inventory/" + variantId + "/receive", admin,
                "{\"quantity\":500}").statusCode()).isEqualTo(200);
        assertThat(request("PATCH", "/api/v1/admin/catalog/variants/" + variantId + "/status", admin,
                "{\"status\":\"ACTIVE\",\"version\":0}").statusCode()).isEqualTo(200);
        String productVersion = mapper.readTree(request("GET", "/api/v1/admin/catalog/products/" + productId, admin, null).body())
                .get("version").asText();
        assertThat(request("PATCH", "/api/v1/admin/catalog/products/" + productId + "/status", admin,
                "{\"status\":\"ACTIVE\",\"version\":" + productVersion + "}").statusCode()).isEqualTo(200);

        // Address validation & ownership.
        assertThat(request("POST", "/api/v1/addresses", customer, """
                {"label":"Home","fullName":"A B","phone":"9876543210","line1":"1 Main",
                 "city":"Pune","state":"MH","postalCode":"123"}
                """).statusCode()).isEqualTo(400);
        String addressId = create(customer, "/api/v1/addresses", """
                {"label":"Home","fullName":"A B","phone":"9876543210","line1":"1 Main",
                 "city":"Pune","state":"MH","postalCode":"411001","isDefault":true}
                """);
        assertThat(mapper.readTree(request("GET", "/api/v1/addresses", customer, null).body()).size()).isEqualTo(1);
        assertThat(request("GET", "/api/v1/addresses", other, null).body()).isEqualTo("[]");
        String secondAddressId = create(customer, "/api/v1/addresses", """
                {\"label\":\"Office\",\"fullName\":\"A B\",\"phone\":\"9876543211\",\"line1\":\"2 Main\",
                 \"city\":\"Pune\",\"state\":\"MH\",\"postalCode\":\"411002\",\"isDefault\":true}
                """);
        JsonNode addresses = mapper.readTree(request("GET", "/api/v1/addresses", customer, null).body());
        assertThat(addresses.size()).isEqualTo(2);
        assertThat(addresses.get(0).get("id").asText()).isEqualTo(secondAddressId);
        assertThat(addresses.get(0).get("isDefault").asBoolean()).isTrue();
        assertThat(addresses.get(1).get("isDefault").asBoolean()).isFalse();
        assertThat(request("DELETE", "/api/v1/addresses/" + secondAddressId, customer, null).statusCode()).isEqualTo(204);

        String key1 = "checkout-key-" + tag + "-1";
        String body = """
                {"addressId":"%s","shippingMethod":"STANDARD","paymentMethod":"COD"}
                """.formatted(addressId);
        // Empty cart checkout fails.
        assertThat(requestWithKey("POST", "/api/v1/checkout", customer, null, body, key1).statusCode()).isEqualTo(400);
        // Missing Idempotency-Key fails.
        assertThat(request("POST", "/api/v1/checkout", customer, body).statusCode()).isEqualTo(400);
        // Add qty 1 => MRP 1500, discount 320, GST 180, net 1180 < 1999 => shipping 99, grand 1279.
        assertThat(request("POST", "/api/v1/cart/items", customer,
                "{\"variantId\":\"" + variantId + "\",\"quantity\":1}").statusCode()).isEqualTo(200);
        // Invalid address/shipping/payment fail.
        assertThat(requestWithKey("POST", "/api/v1/checkout", customer, null, """
                {"addressId":"%s","shippingMethod":"STANDARD","paymentMethod":"COD"}
                """.formatted(UUID.randomUUID()), key1).statusCode()).isEqualTo(404);
        assertThat(requestWithKey("POST", "/api/v1/checkout", customer, null,
                "{\"addressId\":\"" + addressId + "\",\"shippingMethod\":\"EXPRESS\",\"paymentMethod\":\"COD\"}", key1)
                .statusCode()).isEqualTo(400);
        assertThat(requestWithKey("POST", "/api/v1/checkout", customer, null,
                "{\"addressId\":\"" + addressId + "\",\"shippingMethod\":\"STANDARD\",\"paymentMethod\":\"ONLINE\"}", key1)
                .statusCode()).isEqualTo(400);

        HttpResponse<String> placed = requestWithKey("POST", "/api/v1/checkout", customer, null, body, key1);
        assertThat(placed.statusCode()).isEqualTo(201);
        JsonNode order = mapper.readTree(placed.body());
        String orderNumber = order.get("orderNumber").asText();
        assertThat(orderNumber).startsWith("SANVI-");
        assertThat(order.get("subtotal").decimalValue()).isEqualByComparingTo("1500.00");
        assertThat(order.get("discountTotal").decimalValue()).isEqualByComparingTo("320.00");
        assertThat(order.get("taxTotal").decimalValue()).isEqualByComparingTo("180.00");
        assertThat(order.get("shippingTotal").decimalValue()).isEqualByComparingTo("99.00");
        assertThat(order.get("grandTotal").decimalValue()).isEqualByComparingTo("1279.00");
        assertThat(order.get("shippingAddress").get("postalCode").asText()).isEqualTo("411001");
        assertThat(order.get("items").size()).isEqualTo(1);
        assertThat(order.get("items").get(0).get("sku").asText()).isEqualTo(sku);
        assertThat(order.get("statusHistory").size()).isEqualTo(1);
        assertThat(order.get("statusHistory").get(0).get("toStatus").asText()).isEqualTo("PLACED");

        // Idempotent replay returns same order; other customer cannot reuse key.
        assertThat(mapper.readTree(requestWithKey("POST", "/api/v1/checkout", customer, null, body, key1).body())
                .get("orderNumber").asText()).isEqualTo(orderNumber);
        assertThat(requestWithKey("POST", "/api/v1/checkout", other, null, body, key1).statusCode()).isEqualTo(409);

        // Cart converted; get/detail scoped to owner.
        assertThat(mapper.readTree(request("GET", "/api/v1/cart", customer, null).body()).get("itemCount").asInt()).isZero();
        assertThat(mapper.readTree(request("GET", "/api/v1/orders", customer, null).body()).size()).isEqualTo(1);
        assertThat(request("GET", "/api/v1/orders/" + orderNumber, customer, null).statusCode()).isEqualTo(200);
        assertThat(request("GET", "/api/v1/orders/" + orderNumber, other, null).statusCode()).isEqualTo(404);

        // Snapshot immutability enforced by DB trigger.
        UUID orderId = UUID.fromString(jdbcTemplate.queryForObject(
                "SELECT id::text FROM orders WHERE order_number = ?", String.class, orderNumber));
        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                jdbcTemplate.update("UPDATE order_items SET quantity = 99 WHERE order_id = ?", orderId))
                .hasMessageContaining("immutable");

        // Free shipping above threshold on a second order (qty 2 => net 2360).
        assertThat(request("POST", "/api/v1/cart/items", customer,
                "{\"variantId\":\"" + variantId + "\",\"quantity\":2}").statusCode()).isEqualTo(200);
        String key2 = "checkout-key-" + tag + "-2";
        JsonNode order2 = mapper.readTree(requestWithKey("POST", "/api/v1/checkout", customer, null, body, key2).body());
        assertThat(order2.get("shippingTotal").decimalValue()).isEqualByComparingTo("0.00");
        assertThat(order2.get("grandTotal").decimalValue()).isEqualByComparingTo("2360.00");

        List<AuditLog> logs = auditLogRepository.findAll().stream()
                .filter(l -> "ORDER_PLACED".equals(l.getAction()) && orderNumber.equals(l.getEntityId()))
                .toList();
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getDetails().toString()).doesNotContain("StrongPass1", "9876543210", "eyJ");

        assertThat(request("DELETE", "/api/v1/addresses/" + addressId, customer, null).statusCode()).isEqualTo(204);
    }

    private String register(String prefix) throws Exception {
        return registerWithEmail(prefix + "+" + UUID.randomUUID() + "@example.com");
    }

    private String registerWithEmail(String email) throws Exception {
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
        return requestWithKey(method, path, token, null, body, null);
    }

    private HttpResponse<String> requestWithKey(String method, String path, String token, String unused,
                                                String body, String idempotencyKey) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) builder.header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        if (idempotencyKey != null) builder.header("Idempotency-Key", idempotencyKey);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
