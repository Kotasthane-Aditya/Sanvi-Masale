package com.sanvimasale.store.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;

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
                "app.security.login-rate-limit-per-minute=2",
                "app.security.refresh-rate-limit-per-minute=2",
                "app.security.trust-forwarded-headers=false",
                "app.security.trusted-proxy-ips=",
                "app.security.refresh-cookie-secure=false",
                "app.security.refresh-cookie-same-site=Lax",
                "app.security.bootstrap-admin-email=",
                "app.security.bootstrap-admin-password="
        })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class ForwardedHeaderSpoofingIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void spoofedForwardedHeadersDoNotBypassLoginRateLimit() throws Exception {
        String email = "spoof+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"S","lastName":"P"}
                """.formatted(email), null, null, null);
        assertThat(reg.statusCode()).isEqualTo(201);

        for (int i = 1; i <= 2; i++) {
            HttpResponse<String> fail = post("/api/v1/auth/login", """
                    {"email":"%s","password":"WrongPass1"}
                    """.formatted(email), "203.0.113." + i, null, null);
            assertThat(fail.statusCode()).isEqualTo(401);
        }
        HttpResponse<String> limited = post("/api/v1/auth/login", """
                {"email":"%s","password":"WrongPass1"}
                """.formatted(email), "203.0.113.3", null, null);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body()).contains("Too many requests");
    }

    @Test
    void spoofedForwardedHeadersDoNotBypassRefreshRateLimit() throws Exception {
        String email = "spoofref+" + UUID.randomUUID() + "@example.com";
        HttpResponse<String> reg = post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"S","lastName":"P"}
                """.formatted(email), "203.0.113.10", null, null);
        assertThat(reg.statusCode()).isEqualTo(201);

        String cookies = cookieHeader(reg);
        String csrf = csrfCookie(reg);
        for (int i = 1; i <= 2; i++) {
            HttpResponse<String> refreshed = post("/api/v1/auth/refresh", "{}", "203.0.113." + (10 + i), cookies, csrf);
            assertThat(refreshed.statusCode()).isEqualTo(200);
            cookies = cookieHeader(refreshed);
            csrf = csrfCookie(refreshed);
        }
        HttpResponse<String> limited = post("/api/v1/auth/refresh", "{}", "203.0.113.13", cookies, csrf);
        assertThat(limited.statusCode()).isEqualTo(429);
        assertThat(limited.body()).contains("Too many requests");
    }

    private HttpResponse<String> post(String path, String body, String xff, String cookies, String csrf) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body));
        if (xff != null) builder.header("X-Forwarded-For", xff);
        if (cookies != null) builder.header("Cookie", cookies);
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
