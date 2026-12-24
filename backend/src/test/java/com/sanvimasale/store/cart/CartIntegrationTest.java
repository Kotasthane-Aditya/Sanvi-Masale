package com.sanvimasale.store.cart;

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
class CartIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();
    @Autowired private UserRepository userRepository;
    @Autowired private RoleRepository roleRepository;

    @Test
    void customerManagesCartWithServerSidePricingAndAvailabilityRules() throws Exception {
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String adminEmail = "cart-admin-" + tag + "+" + UUID.randomUUID() + "@example.com";
        registerCustomerWithEmail(adminEmail);
        User adminUser = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(adminEmail).orElseThrow();
        adminUser.getRoles().add(roleRepository.findByCode("SUPER_ADMIN").orElseThrow());
        userRepository.saveAndFlush(adminUser);
        String admin = login(adminEmail);
        String customer = registerCustomer("cart-cust-" + tag);

        String categoryId = create(admin, "/api/v1/admin/catalog/categories", """
                {"name":"Cart Cat %s","slug":"cart-cat-%s","status":"ACTIVE","sortOrder":0}
                """.formatted(tag, tag));
        String productId = create(admin, "/api/v1/admin/catalog/products", """
                {"name":"Cart Product %s","slug":"cart-product-%s","categoryId":"%s","gstRate":18,
                 "hsnCode":"940360","gstInclusive":true,"status":"DRAFT"}
                """.formatted(tag, tag, categoryId));
        String variantId = create(admin, "/api/v1/admin/catalog/products/" + productId + "/variants", """
                {"sku":"CART-%s","title":"Natural","mrp":1500.00,"sellingPrice":1180.00,"status":"DRAFT"}
                """.formatted(tag.toUpperCase()));
        assertThat(request("POST", "/api/v1/inventory/" + variantId + "/receive", admin,
                "{\"quantity\":500}").statusCode()).isEqualTo(200);
        assertThat(request("PATCH", "/api/v1/admin/catalog/variants/" + variantId + "/status", admin,
                "{\"status\":\"ACTIVE\",\"version\":0}").statusCode()).isEqualTo(200);
        String productVersion = mapper.readTree(request("GET", "/api/v1/admin/catalog/products/" + productId, admin, null).body())
                .get("version").asText();
        assertThat(request("PATCH", "/api/v1/admin/catalog/products/" + productId + "/status", admin,
                "{\"status\":\"ACTIVE\",\"version\":" + productVersion + "}").statusCode()).isEqualTo(200);

        // Simultaneous first adds (double click, two product cards) must all land in one cart.
        String eager = registerCustomer("cart-eager-" + tag);
        var adds = java.util.stream.IntStream.range(0, 6)
                .mapToObj(i -> client.sendAsync(HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + port + "/api/v1/cart/items"))
                        .header("Content-Type", "application/json")
                        .header("Authorization", "Bearer " + eager)
                        .POST(HttpRequest.BodyPublishers.ofString("{\"variantId\":\"" + variantId + "\",\"quantity\":1}"))
                        .build(), HttpResponse.BodyHandlers.ofString()))
                .toList();
        for (var add : adds) {
            assertThat(add.get().statusCode()).isEqualTo(200);
        }
        assertThat(mapper.readTree(request("GET", "/api/v1/cart", eager, null).body()).get("itemCount").asInt()).isEqualTo(6);

        // Cart requires authenticated CUSTOMER role; each customer has an isolated cart.
        assertThat(request("GET", "/api/v1/cart", null, null).statusCode()).isIn(401, 403);
        assertThat(mapper.readTree(request("GET", "/api/v1/cart", admin, null).body()).get("itemCount").asInt()).isZero();
        HttpResponse<String> empty = request("GET", "/api/v1/cart", customer, null);
        assertThat(empty.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(empty.body()).get("itemCount").asInt()).isZero();

        // Invalid quantity / nonexistent variant.
        assertThat(request("POST", "/api/v1/cart/items", customer, """
                {"variantId":"%s","quantity":0}
                """.formatted(variantId)).statusCode()).isEqualTo(400);
        assertThat(request("POST", "/api/v1/cart/items", customer, """
                {"variantId":"%s","quantity":1}
                """.formatted(UUID.randomUUID())).statusCode()).isEqualTo(404);

        HttpResponse<String> add = request("POST", "/api/v1/cart/items", customer, """
                {"variantId":"%s","quantity":2}
                """.formatted(variantId));
        assertThat(add.statusCode()).isEqualTo(200);
        JsonNode cart = mapper.readTree(add.body());
        assertThat(cart.get("itemCount").asInt()).isEqualTo(2);
        assertThat(cart.get("subtotal").decimalValue()).isEqualByComparingTo("2360.00");
        String itemId = cart.get("items").get(0).get("itemId").asText();
        assertThat(cart.get("items").get(0).get("available").asBoolean()).isTrue();

        // Adding same variant increments quantity; capped at 99 per item.
        assertThat(request("POST", "/api/v1/cart/items", customer, """
                {"variantId":"%s","quantity":98}
                """.formatted(variantId)).statusCode()).isEqualTo(400);
        cart = mapper.readTree(request("POST", "/api/v1/cart/items", customer, """
                {"variantId":"%s","quantity":97}
                """.formatted(variantId)).body());
        assertThat(cart.get("itemCount").asInt()).isEqualTo(99);

        // Update quantity recalculates subtotal.
        cart = mapper.readTree(request("PATCH", "/api/v1/cart/items/" + itemId, customer,
                "{\"quantity\":3}").body());
        assertThat(cart.get("subtotal").decimalValue()).isEqualByComparingTo("3540.00");

        // Admin cannot read customer's cart item; other customer cannot modify it.
        String otherCustomer = registerCustomer("cart-other-" + tag);
        assertThat(request("PATCH", "/api/v1/cart/items/" + itemId, otherCustomer,
                "{\"quantity\":1}").statusCode()).isEqualTo(404);

        // Price refresh: change variant price server-side, then update cart item to refresh snapshot.
        String currentVariantVersion = mapper.readTree(request("GET", "/api/v1/admin/catalog/products/" + productId, admin, null).body())
                .get("variants").get(0).get("version").asText();
        assertThat(request("PUT", "/api/v1/admin/catalog/variants/" + variantId, admin, """
                {"sku":"CART-%s","title":"Natural Updated","mrp":1600.00,"sellingPrice":1200.00,
                 "status":"ACTIVE","version":%s}
                """.formatted(tag.toUpperCase(), currentVariantVersion)).statusCode()).isEqualTo(200);
        cart = mapper.readTree(request("PATCH", "/api/v1/cart/items/" + itemId, customer,
                "{\"quantity\":3}").body());
        assertThat(cart.get("subtotal").decimalValue()).isEqualByComparingTo("3600.00");

        // Deactivating the variant marks the existing cart item unavailable and blocks further adds.
        assertThat(request("PATCH", "/api/v1/admin/catalog/variants/" + variantId + "/status", admin,
                "{\"status\":\"INACTIVE\",\"version\":" + (Integer.parseInt(currentVariantVersion) + 1) + "}").statusCode()).isEqualTo(200);
        cart = mapper.readTree(request("GET", "/api/v1/cart", customer, null).body());
        assertThat(cart.get("items").get(0).get("available").asBoolean()).isFalse();
        assertThat(request("POST", "/api/v1/cart/items", customer, """
                {"variantId":"%s","quantity":1}
                """.formatted(variantId)).statusCode()).isEqualTo(400);
        // Public catalog no longer exposes a product with zero active variants.
        assertThat(request("GET", "/api/v1/catalog/products/cart-product-" + tag, null, null).statusCode()).isEqualTo(404);

        assertThat(request("DELETE", "/api/v1/cart/items/" + itemId, customer, null).statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(request("DELETE", "/api/v1/cart", customer, null).body())
                .get("itemCount").asInt()).isZero();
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
