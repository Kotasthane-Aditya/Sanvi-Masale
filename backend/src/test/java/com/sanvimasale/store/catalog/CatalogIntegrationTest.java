package com.sanvimasale.store.catalog;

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
                "app.security.bootstrap-admin-password="
        })
class CatalogIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;

    @Test
    void adminManagesCategoryTreeAndPublicTreeHidesInactive() throws Exception {
        String token = adminToken("SUPER_ADMIN");
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String parentSlug = "parent-" + tag;
        String childSlug = "child-" + tag;

        HttpResponse<String> parentRes = request("POST", "/api/v1/admin/catalog/categories", token, """
                {"name":"Parent %s","slug":"%s","status":"ACTIVE","sortOrder":1}
                """.formatted(tag, parentSlug));
        assertThat(parentRes.statusCode()).isEqualTo(201);
        String parentId = mapper.readTree(parentRes.body()).get("id").asText();

        HttpResponse<String> childRes = request("POST", "/api/v1/admin/catalog/categories", token, """
                {"name":"Child %s","slug":"%s","parentId":"%s","status":"ACTIVE","sortOrder":2}
                """.formatted(tag, childSlug, parentId));
        assertThat(childRes.statusCode()).isEqualTo(201);
        JsonNode child = mapper.readTree(childRes.body());
        String childId = child.get("id").asText();
        int childVersion = child.get("version").asInt();

        HttpResponse<String> tree = request("GET", "/api/v1/catalog/categories", null, null);
        assertThat(tree.statusCode()).isEqualTo(200);
        JsonNode parentNode = findNode(mapper.readTree(tree.body()), parentId);
        assertThat(parentNode).isNotNull();
        assertThat(findNode(parentNode.get("children"), childId)).isNotNull();

        HttpResponse<String> duplicate = request("POST", "/api/v1/admin/catalog/categories", token, """
                {"name":"Dup %s","slug":"%s","status":"ACTIVE","sortOrder":1}
                """.formatted(tag, parentSlug));
        assertThat(duplicate.statusCode()).isEqualTo(409);

        HttpResponse<String> deactivate = request("PATCH", "/api/v1/admin/catalog/categories/" + childId + "/status",
                token, """
                {"status":"INACTIVE","version":%d}
                """.formatted(childVersion));
        assertThat(deactivate.statusCode()).isEqualTo(200);
        assertThat(request("GET", "/api/v1/catalog/categories/" + childId, null, null).statusCode()).isEqualTo(404);
        assertThat(findNode(mapper.readTree(request("GET", "/api/v1/catalog/categories", null, null).body()), childId)).isNull();

        HttpResponse<String> staleUpdate = request("PUT", "/api/v1/admin/catalog/categories/" + childId, token, """
                {"name":"Stale %s","status":"ACTIVE","sortOrder":2,"version":%d}
                """.formatted(tag, childVersion));
        assertThat(staleUpdate.statusCode()).isEqualTo(409);

        HttpResponse<String> blockedParentDelete = request("DELETE", "/api/v1/admin/catalog/categories/" + parentId, token, null);
        assertThat(blockedParentDelete.statusCode()).isEqualTo(409);

        HttpResponse<String> deleteChild = request("DELETE", "/api/v1/admin/catalog/categories/" + childId, token, null);
        assertThat(deleteChild.statusCode()).isEqualTo(204);
        HttpResponse<String> deleteParent = request("DELETE", "/api/v1/admin/catalog/categories/" + parentId, token, null);
        assertThat(deleteParent.statusCode()).isEqualTo(204);
    }

    @Test
    void productLifecycleVariantsImagesPricingAndPublicFilters() throws Exception {
        String token = adminToken("ADMIN_OPS");
        String tag = UUID.randomUUID().toString().substring(0, 8);
        String catSlug = "cat-" + tag;
        String productSlug = "sanvi-chair-" + tag;
        String sku = "SANVI-" + tag.toUpperCase();

        HttpResponse<String> catRes = request("POST", "/api/v1/admin/catalog/categories", token, """
                {"name":"Furniture %s","slug":"%s","status":"ACTIVE","sortOrder":1}
                """.formatted(tag, catSlug));
        assertThat(catRes.statusCode()).isEqualTo(201);
        String categoryId = mapper.readTree(catRes.body()).get("id").asText();

        HttpResponse<String> productRes = request("POST", "/api/v1/admin/catalog/products", token, """
                {"name":"Sanvi Chair %s","slug":"%s","categoryId":"%s","brand":"Sanvi",
                 "gstRate":18,"hsnCode":"940360","gstInclusive":true,"status":"DRAFT",
                 "specifications":{"material":"teak"}}
                """.formatted(tag, productSlug, categoryId));
        assertThat(productRes.statusCode()).isEqualTo(201);
        JsonNode product = mapper.readTree(productRes.body());
        String productId = product.get("id").asText();
        int productVersion = product.get("version").asInt();

        assertThat(request("GET", "/api/v1/catalog/products/" + productSlug, null, null).statusCode()).isEqualTo(404);
        assertThat(request("PATCH", "/api/v1/admin/catalog/products/" + productId + "/status", token,
                """
                {"status":"ACTIVE","version":%d}
                """.formatted(productVersion)).statusCode()).isEqualTo(400);

        HttpResponse<String> variantRes = request("POST", "/api/v1/admin/catalog/products/" + productId + "/variants", token, """
                {"sku":"%s","title":"Teak / Natural","mrp":1500.00,"sellingPrice":1180.00,"status":"DRAFT",
                 "attributes":{"finish":"natural"}}
                """.formatted(sku));
        assertThat(variantRes.statusCode()).isEqualTo(201);
        JsonNode variant = mapper.readTree(variantRes.body());
        String variantId = variant.get("id").asText();
        int variantVersion = variant.get("version").asInt();

        assertThat(request("POST", "/api/v1/admin/catalog/products/" + productId + "/images", token, """
                {"url":"http://example.com/chair.jpg","sortOrder":0}
                """).statusCode()).isEqualTo(400);
        assertThat(request("POST", "/api/v1/admin/catalog/products/" + productId + "/images", token, """
                {"url":"https://user:pass@example.com/chair.jpg","sortOrder":0}
                """).statusCode()).isEqualTo(400);
        HttpResponse<String> imageRes = request("POST", "/api/v1/admin/catalog/products/" + productId + "/images", token, """
                {"url":"https://cdn.example.com/chair-%s.jpg","altText":"Sanvi chair","sortOrder":0}
                """.formatted(tag));
        assertThat(imageRes.statusCode()).isEqualTo(201);
        String imageId = mapper.readTree(imageRes.body()).get("id").asText();

        assertThat(request("PATCH", "/api/v1/admin/catalog/variants/" + variantId + "/status", token,
                """
                {"status":"ACTIVE","version":%d}
                """.formatted(variantVersion)).statusCode()).isEqualTo(200);
        HttpResponse<String> activate = request("PATCH", "/api/v1/admin/catalog/products/" + productId + "/status", token, """
                {"status":"ACTIVE","version":%d}
                """.formatted(productVersion));
        assertThat(activate.statusCode()).isEqualTo(200);
        int activeVersion = mapper.readTree(activate.body()).get("version").asInt();

        HttpResponse<String> detail = request("GET", "/api/v1/catalog/products/" + productSlug, null, null);
        assertThat(detail.statusCode()).isEqualTo(200);
        JsonNode body = mapper.readTree(detail.body());
        assertThat(body.get("gstRate").decimalValue()).isEqualByComparingTo("18");
        JsonNode price = body.get("variants").get(0).get("price");
        assertThat(price.get("taxableValue").decimalValue()).isEqualByComparingTo("1000.00");
        assertThat(price.get("gstAmount").decimalValue()).isEqualByComparingTo("180.00");
        assertThat(price.get("discountAmount").decimalValue()).isEqualByComparingTo("320.00");
        assertThat(body.get("images").size()).isEqualTo(1);

        HttpResponse<String> search = request("GET",
                "/api/v1/catalog/products?categoryId=" + categoryId + "&q=Chair%20" + tag
                        + "&minPrice=1000&maxPrice=1200&sort=name_asc", null, null);
        assertThat(search.statusCode()).isEqualTo(200);
        assertThat(mapper.readTree(search.body()).get("totalElements").asLong()).isGreaterThanOrEqualTo(1);

        assertThat(request("PUT", "/api/v1/admin/catalog/products/" + productId, token, """
                {"name":"Stale %s","categoryId":"%s","gstRate":18,"status":"ACTIVE","version":%d}
                """.formatted(tag, categoryId, productVersion)).statusCode()).isEqualTo(409);

        HttpResponse<String> update = request("PUT", "/api/v1/admin/catalog/products/" + productId, token, """
                {"name":"Sanvi Chair Updated %s","categoryId":"%s","gstRate":18,"hsnCode":"940360",
                 "status":"ACTIVE","version":%d}
                """.formatted(tag, categoryId, activeVersion));
        assertThat(update.statusCode()).isEqualTo(200);

        assertThat(request("DELETE", "/api/v1/admin/catalog/images/" + imageId, token, null).statusCode()).isEqualTo(204);
        assertThat(request("DELETE", "/api/v1/admin/catalog/products/" + productId, token, null).statusCode()).isEqualTo(204);
        assertThat(request("GET", "/api/v1/catalog/products/" + productSlug, null, null).statusCode()).isEqualTo(404);
        assertThat(request("GET", "/api/v1/admin/catalog/products/" + productId, token, null).statusCode()).isEqualTo(404);
    }

    @Test
    void rbacAndValidationBoundariesAreEnforced() throws Exception {
        String customerToken = registerAndLogin(customerEmail("catalog-cust"), "StrongPass1");
        String superToken = adminToken("SUPER_ADMIN");
        String tag = UUID.randomUUID().toString().substring(0, 8);

        assertThat(request("GET", "/api/v1/admin/catalog/categories", null, null).statusCode()).isIn(401, 403);
        assertThat(request("GET", "/api/v1/admin/catalog/categories", customerToken, null).statusCode()).isEqualTo(403);
        assertThat(request("POST", "/api/v1/admin/catalog/categories", customerToken,
                """
                {"name":"Nope %s","status":"ACTIVE","sortOrder":0}
                """.formatted(tag)).statusCode()).isEqualTo(403);
        assertThat(request("GET", "/api/v1/catalog/categories", null, null).statusCode()).isEqualTo(200);

        assertThat(request("POST", "/api/v1/admin/catalog/categories", superToken, """
                {"name":"Bad Slug %s","slug":"Bad_Slug","status":"ACTIVE","sortOrder":0}
                """.formatted(tag)).statusCode()).isEqualTo(400);

        HttpResponse<String> catRes = request("POST", "/api/v1/admin/catalog/categories", superToken, """
                {"name":"Valid %s","slug":"valid-%s","status":"ACTIVE","sortOrder":0}
                """.formatted(tag, tag));
        assertThat(catRes.statusCode()).isEqualTo(201);
        String categoryId = mapper.readTree(catRes.body()).get("id").asText();

        HttpResponse<String> missingHsn = request("POST", "/api/v1/admin/catalog/products", superToken, """
                {"name":"No HSN %s","categoryId":"%s","gstRate":18,"status":"DRAFT"}
                """.formatted(tag, categoryId));
        assertThat(missingHsn.statusCode()).isEqualTo(400);

        HttpResponse<String> productRes = request("POST", "/api/v1/admin/catalog/products", superToken, """
                {"name":"Pricing %s","categoryId":"%s","gstRate":18,"hsnCode":"940360","status":"DRAFT"}
                """.formatted(tag, categoryId));
        assertThat(productRes.statusCode()).isEqualTo(201);
        String productId = mapper.readTree(productRes.body()).get("id").asText();

        assertThat(request("POST", "/api/v1/admin/catalog/products/" + productId + "/variants", superToken, """
                {"sku":"BAD-%s","title":"Bad price","mrp":100,"sellingPrice":150}
                """.formatted(tag)).statusCode()).isEqualTo(400);
        assertThat(request("POST", "/api/v1/admin/catalog/products/" + productId + "/variants", superToken, """
                {"sku":"lower-%s","title":"Bad sku","mrp":100,"sellingPrice":80}
                """.formatted(tag)).statusCode()).isEqualTo(400);

        HttpResponse<String> variantRes = request("POST", "/api/v1/admin/catalog/products/" + productId + "/variants", superToken, """
                {"sku":"VALID-%s","title":"Good","mrp":100,"sellingPrice":80}
                """.formatted(tag.toUpperCase()));
        assertThat(variantRes.statusCode()).isEqualTo(201);
        String variantId = mapper.readTree(variantRes.body()).get("id").asText();

        assertThat(request("POST", "/api/v1/admin/catalog/products/" + productId + "/variants", superToken, """
                {"sku":"VALID-%s","title":"Duplicate SKU","mrp":100,"sellingPrice":80}
                """.formatted(tag.toUpperCase())).statusCode()).isEqualTo(409);
        assertThat(request("DELETE", "/api/v1/admin/catalog/variants/" + variantId, superToken, null).statusCode()).isEqualTo(204);
        assertThat(request("DELETE", "/api/v1/admin/catalog/products/" + productId, superToken, null).statusCode()).isEqualTo(204);
        assertThat(request("DELETE", "/api/v1/admin/catalog/categories/" + categoryId, superToken, null).statusCode()).isEqualTo(204);
    }

    @Test
    void catalogMutationsAreAuditedWithoutSecrets() throws Exception {
        String superToken = adminToken("SUPER_ADMIN");
        String tag = UUID.randomUUID().toString().substring(0, 8);
        HttpResponse<String> catRes = request("POST", "/api/v1/admin/catalog/categories", superToken, """
                {"name":"Audit %s","slug":"audit-%s","status":"ACTIVE","sortOrder":0}
                """.formatted(tag, tag));
        assertThat(catRes.statusCode()).isEqualTo(201);
        String categoryId = mapper.readTree(catRes.body()).get("id").asText();

        List<AuditLog> logs = auditLogRepository.findAll().stream()
                .filter(l -> "CATALOG_CATEGORY_CREATED".equals(l.getAction())
                        && categoryId.equals(l.getEntityId()))
                .toList();
        assertThat(logs).hasSize(1);
        assertThat(logs.get(0).getDetails().toString()).doesNotContain("StrongPass1", "eyJ");
        assertThat(request("DELETE", "/api/v1/admin/catalog/categories/" + categoryId, superToken, null).statusCode()).isEqualTo(204);
    }

    private String adminToken(String role) throws Exception {
        String email = customerEmail("catalog-" + role.toLowerCase());
        String token = registerAndLogin(email, "StrongPass1");
        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseThrow();
        user.getRoles().add(roleRepository.findByCode(role).orElseThrow());
        userRepository.saveAndFlush(user);
        return loginOnly(email, "StrongPass1");
    }

    private String customerEmail(String prefix) {
        return prefix + "+" + UUID.randomUUID() + "@example.com";
    }

    private String registerAndLogin(String email, String password) throws Exception {
        HttpResponse<String> reg = request("POST", "/api/v1/auth/register", null, """
                {"email":"%s","password":"%s","firstName":"C","lastName":"T"}
                """.formatted(email, password));
        assertThat(reg.statusCode()).isEqualTo(201);
        return mapper.readTree(reg.body()).get("accessToken").asText();
    }

    private String loginOnly(String email, String password) throws Exception {
        HttpResponse<String> login = request("POST", "/api/v1/auth/login", null, """
                {"email":"%s","password":"%s"}
                """.formatted(email, password));
        assertThat(login.statusCode()).isEqualTo(200);
        return mapper.readTree(login.body()).get("accessToken").asText();
    }

    private HttpResponse<String> request(String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        if (body != null) builder.header("Content-Type", "application/json");
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private JsonNode findNode(JsonNode array, String id) {
        for (JsonNode node : array) {
            if (id.equals(node.get("id").asText())) return node;
            JsonNode nested = findNode(node.get("children"), id);
            if (nested != null) return nested;
        }
        return null;
    }
}
