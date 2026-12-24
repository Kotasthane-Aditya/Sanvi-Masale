package com.sanvimasale.store.auth;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.annotation.DirtiesContext;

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
                "app.security.login-rate-limit-per-minute=2",
                "app.security.refresh-rate-limit-per-minute=2",
                "app.security.trust-forwarded-headers=true",
                "app.security.trusted-proxy-ips=127.0.0.1",
                "app.security.refresh-cookie-secure=false",
                "app.security.refresh-cookie-same-site=Lax",
                "app.security.bootstrap-admin-email=",
                "app.security.bootstrap-admin-password="
        })
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_EACH_TEST_METHOD)
class TrustedProxyIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void trustedProxyUsesForwardedClientIpForRateLimiting() throws Exception {
        String accountA = "proxya+" + UUID.randomUUID() + "@example.com";
        String accountB = "proxyb+" + UUID.randomUUID() + "@example.com";
        String clientIp1 = "198.51.100.10";
        String clientIp2 = "198.51.100.11";

        assertThat(register(accountA, clientIp1).statusCode()).isEqualTo(201);
        assertThat(failedLogin(accountA, clientIp1).statusCode()).isEqualTo(401);
        assertThat(failedLogin(accountA, clientIp1).statusCode()).isEqualTo(401);
        assertThat(register(accountB, clientIp1).statusCode()).isEqualTo(201);

        // Account B has an empty login bucket, but clientIp1 already exhausted the IP bucket.
        HttpResponse<String> sameIpBlocked = failedLogin(accountB, clientIp1);
        assertThat(sameIpBlocked.statusCode()).isEqualTo(429);
        assertThat(sameIpBlocked.body()).contains("Too many requests");

        // A different forwarded client IP gets its own bucket.
        assertThat(failedLogin(accountB, clientIp2).statusCode()).isEqualTo(401);
    }

    @Test
    void trustedProxyIgnoresSpoofedPrefixInForwardedChain() throws Exception {
        String accountA = "chaina+" + UUID.randomUUID() + "@example.com";
        String accountB = "chainb+" + UUID.randomUUID() + "@example.com";
        String realClientIp1 = "198.51.100.20";
        String realClientIp2 = "198.51.100.21";

        assertThat(register(accountA, "203.0.113.1, " + realClientIp1).statusCode()).isEqualTo(201);
        assertThat(failedLogin(accountA, "203.0.113.2, " + realClientIp1).statusCode()).isEqualTo(401);
        assertThat(failedLogin(accountA, "203.0.113.3, " + realClientIp1).statusCode()).isEqualTo(401);
        assertThat(register(accountB, "203.0.113.99, " + realClientIp1).statusCode()).isEqualTo(201);

        // Changing only the spoofed prefix must not reset the bucket of the rightmost untrusted client IP.
        HttpResponse<String> sameClientBlocked = failedLogin(accountB, "203.0.113.98, " + realClientIp1);
        assertThat(sameClientBlocked.statusCode()).isEqualTo(429);
        assertThat(sameClientBlocked.body()).contains("Too many requests");

        // A different rightmost untrusted client IP is a separate bucket.
        assertThat(failedLogin(accountB, "203.0.113.97, " + realClientIp2).statusCode()).isEqualTo(401);
    }

    private HttpResponse<String> register(String email, String xff) throws Exception {
        return post("/api/v1/auth/register", """
                {"email":"%s","password":"StrongPass1","firstName":"P","lastName":"R"}
                """.formatted(email), xff);
    }

    private HttpResponse<String> failedLogin(String email, String xff) throws Exception {
        return post("/api/v1/auth/login", """
                {"email":"%s","password":"WrongPass1"}
                """.formatted(email), xff);
    }

    private HttpResponse<String> post(String path, String body, String xff) throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .header("X-Forwarded-For", xff)
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }
}
