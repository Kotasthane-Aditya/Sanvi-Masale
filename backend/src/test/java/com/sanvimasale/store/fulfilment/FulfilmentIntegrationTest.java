package com.sanvimasale.store.fulfilment;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.repository.RoleRepository;
import com.sanvimasale.store.auth.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.security.jwt-secret=test-jwt-secret-for-local-tests-only-32-bytes-minimum",
                "app.security.login-rate-limit-per-minute=200",
                "app.security.bootstrap-admin-email=",
                "app.security.bootstrap-admin-password=",
                "app.checkout.cod-enabled=true",
                "app.demo.enabled=false"
        })
class FulfilmentIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;

    private String admin;
    private String warehouse;
    private String customer;
    private String variantId;
    private String addressId;

    /** Browsers send a preflight first; the API client used elsewhere in the tests does not. */
    @Test
    void browserPortalsMaySendTheIdempotencyKeyWhenPlacingAnOrder() throws Exception {
        HttpResponse<String> preflight = client.send(HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + "/api/v1/checkout"))
                .method("OPTIONS", HttpRequest.BodyPublishers.noBody())
                .header("Origin", "http://localhost:3000")
                .header("Access-Control-Request-Method", "POST")
                .header("Access-Control-Request-Headers", "authorization,content-type,idempotency-key")
                .build(), HttpResponse.BodyHandlers.ofString());
        assertThat(preflight.statusCode()).isEqualTo(200);
        assertThat(preflight.headers().firstValue("Access-Control-Allow-Headers").orElse("").toLowerCase())
                .contains("idempotency-key");
    }

    @Test
    void orderMovesThroughWarehouseAndKeepsStockCorrect() throws Exception {
        setUpShop();

        // Cannot order more than is in stock.
        assertThat(send("POST", "/api/v1/cart/items", customer,
                "{\"variantId\":\"" + variantId + "\",\"quantity\":11}").statusCode()).isEqualTo(409);

        String first = placeOrder(4);
        assertStock(10, 4);

        // Customers cannot use staff APIs, and warehouse staff cannot confirm orders.
        assertThat(send("GET", "/api/v1/admin/orders", customer, null).statusCode()).isEqualTo(403);
        assertThat(send("GET", "/api/v1/warehouse/orders", customer, null).statusCode()).isEqualTo(403);
        assertThat(send("GET", "/api/v1/inventory", customer, null).statusCode()).isEqualTo(403);
        assertThat(send("POST", "/api/v1/admin/orders/" + first + "/confirm", warehouse, null).statusCode()).isEqualTo(403);

        // Unconfirmed orders are hidden from the warehouse and cannot be picked.
        assertThat(send("GET", "/api/v1/warehouse/orders", warehouse, null).body()).doesNotContain(first);
        assertThat(warehouseStep(first, "start-picking", null)).isEqualTo(409);

        assertThat(send("POST", "/api/v1/admin/orders/" + first + "/confirm", admin, null).statusCode()).isEqualTo(200);
        assertThat(send("POST", "/api/v1/orders/" + first + "/cancel", customer, null).statusCode()).isEqualTo(409);
        assertThat(warehouseStep(first, "start-picking", null)).isEqualTo(200);
        assertThat(warehouseStep(first, "dispatch", "{\"courierName\":\"Local\"}")).isEqualTo(409);
        assertThat(warehouseStep(first, "pack", null)).isEqualTo(200);
        assertThat(warehouseStep(first, "dispatch", "{\"courierName\":\"\"}")).isEqualTo(400);
        assertThat(warehouseStep(first, "dispatch", "{\"courierName\":\"Local\",\"trackingNumber\":\"T1\"}")).isEqualTo(200);
        assertStock(6, 0);
        assertThat(warehouseStep(first, "deliver", null)).isEqualTo(200);

        JsonNode delivered = json(send("GET", "/api/v1/orders/" + first, customer, null));
        assertThat(delivered.get("status").asText()).isEqualTo("DELIVERED");
        assertThat(delivered.get("paymentStatus").asText()).isEqualTo("PAID");
        assertThat(delivered.get("trackingNumber").asText()).isEqualTo("T1");
        assertThat(delivered.get("statusHistory").size()).isEqualTo(6);

        // Cancelling releases the reservation, once.
        String second = placeOrder(2);
        assertStock(6, 2);
        assertThat(send("POST", "/api/v1/orders/" + second + "/cancel", customer, null).statusCode()).isEqualTo(200);
        assertStock(6, 0);
        assertThat(send("POST", "/api/v1/admin/orders/" + second + "/cancel", admin, "{}").statusCode()).isEqualTo(409);

        JsonNode dashboard = json(send("GET", "/api/v1/admin/dashboard", admin, null));
        assertThat(dashboard.get("totalOrders").asLong()).isGreaterThanOrEqualTo(2);
        assertThat(dashboard.get("ordersByStatus").has("DELIVERED")).isTrue();
    }

    private void setUpShop() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        admin = staff("ful-admin-" + tag, "SUPER_ADMIN");
        warehouse = staff("ful-wh-" + tag, "WAREHOUSE_ASSOCIATE");
        customer = register("ful-cust-" + tag + "@example.com");

        String categoryId = create(admin, "/api/v1/admin/catalog/categories", """
                {"name":"Ful %s","slug":"ful-%s","status":"ACTIVE","sortOrder":0}""".formatted(tag, tag));
        String productId = create(admin, "/api/v1/admin/catalog/products", """
                {"name":"Ful Masala %s","slug":"ful-masala-%s","categoryId":"%s","gstRate":5,"hsnCode":"0910",
                 "gstInclusive":true,"status":"DRAFT"}""".formatted(tag, tag, categoryId));
        variantId = create(admin, "/api/v1/admin/catalog/products/" + productId + "/variants", """
                {"sku":"FUL-%s","title":"200 g","mrp":150,"sellingPrice":130,"status":"ACTIVE"}"""
                .formatted(tag.toUpperCase()));
        String version = json(send("GET", "/api/v1/admin/catalog/products/" + productId, admin, null)).get("version").asText();
        assertThat(send("PATCH", "/api/v1/admin/catalog/products/" + productId + "/status", admin,
                "{\"status\":\"ACTIVE\",\"version\":" + version + "}").statusCode()).isEqualTo(200);
        assertThat(send("POST", "/api/v1/inventory/" + variantId + "/receive", warehouse,
                "{\"quantity\":10}").statusCode()).isEqualTo(200);
        addressId = create(customer, "/api/v1/addresses", """
                {"label":"Home","fullName":"A B","phone":"9876543210","line1":"1 Main",
                 "city":"Pune","state":"MH","postalCode":"411001"}""");
    }

    private String placeOrder(int quantity) throws Exception {
        assertThat(send("POST", "/api/v1/cart/items", customer,
                "{\"variantId\":\"" + variantId + "\",\"quantity\":" + quantity + "}").statusCode()).isEqualTo(200);
        HttpResponse<String> placed = send("POST", "/api/v1/checkout", customer,
                "{\"addressId\":\"" + addressId + "\",\"shippingMethod\":\"STANDARD\",\"paymentMethod\":\"COD\"}");
        assertThat(placed.statusCode()).isEqualTo(201);
        return json(placed).get("orderNumber").asText();
    }

    private void assertStock(int onHand, int reserved) throws Exception {
        for (JsonNode row : json(send("GET", "/api/v1/inventory", admin, null))) {
            if (row.get("variantId").asText().equals(variantId)) {
                assertThat(row.get("onHand").asInt()).isEqualTo(onHand);
                assertThat(row.get("reserved").asInt()).isEqualTo(reserved);
                return;
            }
        }
        throw new AssertionError("variant missing from inventory");
    }

    private int warehouseStep(String order, String step, String body) throws Exception {
        return send("POST", "/api/v1/warehouse/orders/" + order + "/" + step, warehouse, body).statusCode();
    }

    private String staff(String prefix, String role) throws Exception {
        String email = prefix + "@example.com";
        String token = register(email);
        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseThrow();
        user.getRoles().add(roleRepository.findByCode(role).orElseThrow());
        userRepository.saveAndFlush(user);
        return token;
    }

    private String register(String email) throws Exception {
        HttpResponse<String> response = send("POST", "/api/v1/auth/register", null,
                "{\"email\":\"" + email + "\",\"password\":\"StrongPass1\",\"firstName\":\"T\"}");
        assertThat(response.statusCode()).isEqualTo(201);
        return json(response).get("accessToken").asText();
    }

    private String create(String token, String path, String body) throws Exception {
        HttpResponse<String> response = send("POST", path, token, body);
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return json(response).get("id").asText();
    }

    private JsonNode json(HttpResponse<String> response) throws Exception {
        return mapper.readTree(response.body());
    }

    private HttpResponse<String> send(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body))
                .header("Idempotency-Key", UUID.randomUUID().toString());
        if (body != null) builder.header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }
}
