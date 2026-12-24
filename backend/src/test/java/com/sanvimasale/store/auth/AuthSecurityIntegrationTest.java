package com.sanvimasale.store.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sanvimasale.store.auth.entity.AuditLog;
import com.sanvimasale.store.auth.entity.LoginActivity;
import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.repository.AuditLogRepository;
import com.sanvimasale.store.auth.repository.LoginActivityRepository;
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
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.security.jwt-secret=test-jwt-secret-for-local-tests-only-32-bytes-minimum",
                "app.security.jwt-issuer=test-issuer",
                "app.security.jwt-audience=test-audience",
                "app.security.access-token-ttl-seconds=900",
                "app.security.refresh-token-ttl-seconds=604800",
                "app.security.max-failed-login-attempts=5",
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
class AuthSecurityIntegrationTest {

    @LocalServerPort
    private int port;

    @Autowired
    private UserRepository userRepository;
    @Autowired
    private RoleRepository roleRepository;
    @Autowired
    private AuditLogRepository auditLogRepository;
    @Autowired
    private LoginActivityRepository loginActivityRepository;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void rolePermissionMatrixForAdminUsersEndpoint() throws Exception {
        String email = "matrix+" + UUID.randomUUID() + "@example.com";
        String password = "StrongPass1";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"%s","firstName":"M","lastName":"X","roles":["SUPER_ADMIN"]}
                """.formatted(email, password), null, null, null);
        assertThat(reg.statusCode()).isEqualTo(201);
        // extra roles field in public registration must be ignored
        assertThat(objectMapper.readTree(reg.body()).get("user").get("roles").toString())
                .contains("CUSTOMER").doesNotContain("SUPER_ADMIN");

        for (String roleCode : List.of("CUSTOMER", "ADMIN_OPS", "MANUFACTURING_MANAGER", "SUPPORT_AGENT", "WAREHOUSE_MANAGER", "WAREHOUSE_ASSOCIATE")) {
            User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseThrow();
            assignRole(user, roleCode);
            String token = login(email, password);
            HttpResponse<String> res = get("/api/v1/admin/users", token);
            assertThat(res.statusCode()).as("role %s must not access admin users", roleCode).isEqualTo(403);
        }

        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseThrow();
        assignRole(user, "SUPER_ADMIN");
        String adminToken = login(email, password);
        assertThat(get("/api/v1/admin/users", adminToken).statusCode()).isEqualTo(200);

        // SUPER_ADMIN can assign role; audit entry must be created without secrets
        String targetEmail = "assign+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> targetReg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"T","lastName":"A"}
                """.formatted(targetEmail), null, null, null);
        String targetId = objectMapper.readTree(targetReg.body()).get("user").get("id").asText();
        HttpResponse<String> assign = post("/api/v1/admin/users/" + targetId + "/roles?role=ADMIN_OPS",
                "{}", adminToken, null, null);
        assertThat(assign.statusCode()).isEqualTo(200);
        assertThat(objectMapper.readTree(assign.body()).get("roles").toString()).contains("ADMIN_OPS");
        assertThat(auditLogRepository.findAll()).anySatisfy(log ->
                assertThat(log.getAction()).isEqualTo("AUTH_ROLE_ASSIGNED"));
    }

    @Test
    void refreshReuseDetectionRevokesFamily() throws Exception {
        String email = "reuse+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"R","lastName":"U"}
                """.formatted(email), null, null, null);
        String firstCookie = cookieHeader(reg);
        String firstCsrf = csrfCookie(reg);

        HttpResponse<String> refresh = post("/api/v1/auth/refresh", "{}", null, firstCookie, firstCsrf);
        assertThat(refresh.statusCode()).isEqualTo(200);
        String secondCookie = cookieHeader(refresh);
        String secondCsrf = csrfCookie(refresh);
        assertThat(secondCookie).isNotEqualTo(firstCookie);

        // replay revoked token -> family revoked
        HttpResponse<String> replay = post("/api/v1/auth/refresh", "{}", null, firstCookie, firstCsrf);
        assertThat(replay.statusCode()).isEqualTo(401);

        HttpResponse<String> afterReplay = post("/api/v1/auth/refresh", "{}", null, secondCookie, secondCsrf);
        assertThat(afterReplay.statusCode()).isEqualTo(401);
    }

    @Test
    void logoutAllInvalidatesAllRefreshTokensAndAccessTokens() throws Exception {
        String email = "out+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"L","lastName":"O"}
                """.formatted(email), null, null, null);
        JsonNode regJson = objectMapper.readTree(reg.body());
        String access = regJson.get("accessToken").asText();
        String cookie = cookieHeader(reg);
        String csrf = csrfCookie(reg);

        HttpResponse<String> login = post("/api/v1/auth/login", """
                {"email":"%s","password":"StrongPass1"}
                """.formatted(email), null, null, null);
        String secondCookie = cookieHeader(login);
        String secondCsrf = csrfCookie(login);

        HttpResponse<String> out = post("/api/v1/auth/logout-all", "{}", access, cookie, csrf);
        assertThat(out.statusCode()).isEqualTo(200);

        assertThat(get("/api/v1/auth/me", access).statusCode()).isIn(401, 403);
        assertThat(post("/api/v1/auth/refresh", "{}", null, cookie, csrf).statusCode()).isEqualTo(401);
        assertThat(post("/api/v1/auth/refresh", "{}", null, secondCookie, secondCsrf).statusCode()).isEqualTo(401);
    }

    @Test
    void mustChangePasswordBlocksOtherEndpoints() throws Exception {
        String email = "must+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"M","lastName":"P"}
                """.formatted(email), null, null, null);
        String access = objectMapper.readTree(reg.body()).get("accessToken").asText();
        String cookie = cookieHeader(reg);
        String csrf = csrfCookie(reg);

        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseThrow();
        user.setMustChangePassword(true);
        userRepository.save(user);

        // /me still allowed; admin endpoint denied until password changed
        assertThat(get("/api/v1/auth/me", access).statusCode()).isEqualTo(200);
        assertThat(get("/api/v1/admin/users", access).statusCode()).isIn(401, 403);

        HttpResponse<String> change = post("/api/v1/auth/change-password", """
                {"currentPassword":"StrongPass1","newPassword":"NewStrongPass1"}
                """, access, cookie, csrf);
        assertThat(change.statusCode()).isEqualTo(200);
        user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNull(email).orElseThrow();
        assertThat(user.isMustChangePassword()).isFalse();
    }

    @Test
    void auditAndLoginActivityContainNoSecrets() throws Exception {
        String email = "audit+" + UUID.randomUUID() + "@example.com";
        String password = "StrongPass1";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"%s","firstName":"A","lastName":"U"}
                """.formatted(email, password), null, null, null);
        String access = objectMapper.readTree(reg.body()).get("accessToken").asText();
        String refresh = cookieHeader(reg);
        String csrf = csrfCookie(reg);
        post("/api/v1/auth/change-password", """
                {"currentPassword":"StrongPass1","newPassword":"NewStrongPass1"}
                """, access, refresh, csrf);

        for (AuditLog log : auditLogRepository.findAll()) {
            String serialized = serialize(log.getActorEmail(), log.getAction(), log.getDetails(), log.getUserAgent());
            assertThat(serialized).doesNotContain("StrongPass1", "NewStrongPass1", "sanvi_refresh_token=");
        }
        for (LoginActivity activity : loginActivityRepository.findAll()) {
            String serialized = serialize(activity.getEmail(), activity.getFailureReason(), activity.getEventType(), activity.getUserAgent());
            assertThat(serialized).doesNotContain("StrongPass1", "NewStrongPass1", "sanvi_refresh_token=");
        }
    }

    private void assignRole(User user, String code) {
        Role role = roleRepository.findByCode(code).orElseThrow();
        user.setRoles(new HashSet<>(List.of(role)));
        userRepository.save(user);
    }

    private String login(String email, String password) throws Exception {
        HttpResponse<String> res = post("/api/v1/auth/login", """
                {"email":"%s","password":"%s"}
                """.formatted(email, password), null, null, null);
        assertThat(res.statusCode()).isEqualTo(200);
        return objectMapper.readTree(res.body()).get("accessToken").asText();
    }

    private String serialize(Object... parts) {
        StringBuilder sb = new StringBuilder();
        for (Object p : parts) if (p != null) sb.append(p.toString()).append(' ');
        return sb.toString();
    }

    private HttpResponse<String> post(String path, String body, String bearer, String refreshCookie, String csrf) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (bearer != null) builder.header("Authorization", "Bearer " + bearer);
        if (refreshCookie != null) builder.header("Cookie", refreshCookie);
        if (csrf != null) builder.header("X-CSRF-Token", csrf);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> get(String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .GET();
        if (token != null) builder.header("Authorization", "Bearer " + token);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private String cookieHeader(HttpResponse<String> response) {
        List<String> cookies = response.headers().allValues("set-cookie");
        String refresh = cookies.stream().filter(c -> c.startsWith("sanvi_refresh_token=")).findFirst().orElse("");
        String csrf = cookies.stream().filter(c -> c.startsWith("sanvi_csrf_token=")).findFirst().orElse("");
        String r = refresh.contains(";") ? refresh.substring(0, refresh.indexOf(';')) : refresh;
        String c = csrf.contains(";") ? csrf.substring(0, csrf.indexOf(';')) : csrf;
        return (r + "; " + c).replaceAll("^; |; $", "");
    }

    private String csrfCookie(HttpResponse<String> response) {
        return response.headers().allValues("set-cookie").stream()
                .filter(c -> c.startsWith("sanvi_csrf_token="))
                .map(c -> c.substring("sanvi_csrf_token=".length(), c.indexOf(';')))
                .findFirst().orElse(null);
    }
}
