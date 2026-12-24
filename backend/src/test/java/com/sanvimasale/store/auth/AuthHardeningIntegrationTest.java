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
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
class AuthHardeningIntegrationTest {

    @LocalServerPort
    private int port;

    private final ObjectMapper objectMapper = new ObjectMapper().findAndRegisterModules();
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void concurrentRefreshAllowsOnlyOneSuccess() throws Exception {
        String email = "race+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"Race","lastName":"User"}
                """.formatted(email), null, null, null);
        assertThat(reg.statusCode()).isEqualTo(201);
        String refreshCookie = cookieHeader(reg);
        String csrf = csrfCookie(reg);

        ExecutorService pool = Executors.newFixedThreadPool(2);
        List<Callable<Integer>> tasks = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            tasks.add(() -> post("/api/v1/auth/refresh", "{}", null, refreshCookie, csrf).statusCode());
        }
        List<Future<Integer>> futures = pool.invokeAll(tasks);
        pool.shutdown();
        List<Integer> codes = new ArrayList<>();
        for (Future<Integer> f : futures) codes.add(f.get());
        assertThat(codes).contains(200);
        assertThat(codes.stream().filter(c -> c == 200).count()).isEqualTo(1);
        assertThat(codes.stream().filter(c -> c == 401).count()).isEqualTo(1);
    }

    @Test
    void unauthenticatedRefreshWithoutCookieFails() throws Exception {
        HttpResponse<String> res = post("/api/v1/auth/refresh", "{}", null, null, "fake");
        assertThat(res.statusCode()).isIn(401, 403);
    }

    @Test
    void changePasswordWrongCurrentPasswordFails() throws Exception {
        String email = "cpbad+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"C","lastName":"P"}
                """.formatted(email), null, null, null);
        JsonNode regJson = objectMapper.readTree(reg.body());
        String access = regJson.get("accessToken").asText();
        String refreshCookie = cookieHeader(reg);
        String csrf = csrfCookie(reg);

        HttpResponse<String> changed = post("/api/v1/auth/change-password", """
                {"currentPassword":"WrongPass1","newPassword":"NewStrongPass1"}
                """, access, refreshCookie, csrf);
        assertThat(changed.statusCode()).isEqualTo(400);
        assertThat(changed.body()).contains("Current password is incorrect");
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
