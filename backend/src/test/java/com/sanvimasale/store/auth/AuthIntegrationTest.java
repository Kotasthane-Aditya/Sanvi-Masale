package com.sanvimasale.store.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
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
                "app.security.max-failed-login-attempts=5",
                "app.security.lockout-minutes=15",
                "app.security.login-rate-limit-per-minute=100",
                "app.security.refresh-rate-limit-per-minute=100",
                "app.security.trust-forwarded-headers=false",
                "app.security.trusted-proxy-ips=",
                "app.security.refresh-cookie-secure=false",
                "app.security.refresh-cookie-same-site=Lax",
                "app.security.bootstrap-admin-email=",
                "app.security.bootstrap-admin-password="
        })
class AuthIntegrationTest {

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void registerLoginRefreshMeAndLogoutFlowWorks() throws Exception {
        String email = "user+" + UUID.randomUUID() + "@example.com";
        String password = "StrongPass1";

        HttpResponse<String> regRes = postRaw("/api/v1/auth/register", """
                {"email":"%s","password":"%s","firstName":"Test","lastName":"User"}
                """.formatted(email, password), null, null);
        assertThat(regRes.statusCode()).isEqualTo(201);
        JsonNode registered = objectMapper.readTree(regRes.body());
        assertThat(registered.get("accessToken").asText()).isNotBlank();
        assertThat(registered.get("user").get("email").asText()).isEqualTo(email);
        assertThat(registered.get("user").get("roles").toString()).contains("CUSTOMER");
        String regRefreshCookie = cookieHeader(regRes);
        String regCsrf = csrfCookie(regRes);
        assertThat(regRefreshCookie).contains("sanvi_refresh_token=");
        assertThat(regCsrf).isNotBlank();

        HttpResponse<String> loginRes = postRaw("/api/v1/auth/login", """
                {"email":"%s","password":"%s"}
                """.formatted(email, password), null, null);
        assertThat(loginRes.statusCode()).isEqualTo(200);
        JsonNode login = objectMapper.readTree(loginRes.body());
        String accessToken = login.get("accessToken").asText();
        String refreshCookie = cookieHeader(loginRes);
        String csrf = csrfCookie(loginRes);

        HttpResponse<String> me = get("/api/v1/auth/me", accessToken);
        assertThat(me.statusCode()).isEqualTo(200);
        JsonNode meJson = objectMapper.readTree(me.body());
        assertThat(meJson.get("email").asText()).isEqualTo(email);

        HttpResponse<String> refreshNoCsrf = postRaw("/api/v1/auth/refresh", "{}", refreshCookie, null);
        assertThat(refreshNoCsrf.statusCode()).isEqualTo(403);

        HttpResponse<String> refreshRes = postRaw("/api/v1/auth/refresh", "{}", refreshCookie, csrf);
        assertThat(refreshRes.statusCode()).isEqualTo(200);
        JsonNode refreshed = objectMapper.readTree(refreshRes.body());
        assertThat(refreshed.get("accessToken").asText()).isNotBlank();
        String newRefreshCookie = cookieHeader(refreshRes);
        String newCsrf = csrfCookie(refreshRes);
        assertThat(newRefreshCookie).isNotEqualTo(refreshCookie);

        HttpResponse<String> oldRefresh = postRaw("/api/v1/auth/refresh", "{}", refreshCookie, csrf);
        assertThat(oldRefresh.statusCode()).isEqualTo(401);

        HttpResponse<String> logout = postRaw("/api/v1/auth/logout", "{}", newRefreshCookie, newCsrf);
        assertThat(logout.statusCode()).isEqualTo(200);
    }

    @Test
    void adminEndpointRequiresAuthenticationAndRole() throws Exception {
        HttpResponse<String> unauth = get("/api/v1/admin/users", null);
        assertThat(unauth.statusCode()).isIn(401, 403);

        String email = "customer+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> regRes = postRaw("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"C","lastName":"U"}
                """.formatted(email), null, null);
        JsonNode reg = objectMapper.readTree(regRes.body());
        String token = reg.get("accessToken").asText();

        HttpResponse<String> forbidden = get("/api/v1/admin/users", token);
        assertThat(forbidden.statusCode()).isEqualTo(403);
    }

    @Test
    void loginLockoutReturnsGenericError() throws Exception {
        String email = "lock+" + UUID.randomUUID() + "@example.com";
        postRaw("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"Lock","lastName":"User"}
                """.formatted(email), null, null);

        for (int i = 0; i < 5; i++) {
            postRaw("/api/v1/auth/login", """
                    {"email":"%s","password":"WrongPass1"}
                    """.formatted(email), null, null);
        }
        HttpResponse<String> locked = postRaw("/api/v1/auth/login", """
                {"email":"%s","password":"StrongPass1"}
                """.formatted(email), null, null);
        assertThat(locked.statusCode()).isEqualTo(401);
        assertThat(locked.body()).contains("Invalid email or password");
        assertThat(locked.body()).doesNotContain("locked");
    }

    @Test
    void registerDuplicateReturnsGenericConflict() throws Exception {
        String email = "dup+" + UUID.randomUUID() + "@example.com";
        String payload = """
                {"email":"%s","password":"StrongPass1","firstName":"D","lastName":"U"}
                """.formatted(email);
        HttpResponse<String> first = postRaw("/api/v1/auth/register", payload, null, null);
        assertThat(first.statusCode()).isEqualTo(201);
        HttpResponse<String> second = postRaw("/api/v1/auth/register", payload, null, null);
        assertThat(second.statusCode()).isEqualTo(409);
        assertThat(second.body()).contains("Registration could not be completed");
        assertThat(second.body()).doesNotContain("already registered");
    }

    @Test
    void changePasswordRevokesRefreshAndInvalidatesAccessToken() throws Exception {
        String email = "cp+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = postRaw("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"C","lastName":"P"}
                """.formatted(email), null, null);
        JsonNode regJson = objectMapper.readTree(reg.body());
        String access = regJson.get("accessToken").asText();
        String refreshCookie = cookieHeader(reg);
        String csrf = csrfCookie(reg);

        HttpResponse<String> changed = postRaw("/api/v1/auth/change-password", """
                {"currentPassword":"StrongPass1","newPassword":"NewStrongPass1"}
                """, access, refreshCookie, csrf);
        assertThat(changed.statusCode()).isEqualTo(200);

        HttpResponse<String> meOld = get("/api/v1/auth/me", access);
        assertThat(meOld.statusCode()).isIn(401, 403);

        HttpResponse<String> refreshOld = postRaw("/api/v1/auth/refresh", "{}", refreshCookie, csrf);
        assertThat(refreshOld.statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> postRaw(String path, String body, String refreshCookie, String csrf) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (refreshCookie != null) builder.header("Cookie", refreshCookie);
        if (csrf != null) builder.header("X-CSRF-Token", csrf);
        return client.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> postRaw(String path, String body, String bearer, String refreshCookie, String csrf) throws Exception {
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
