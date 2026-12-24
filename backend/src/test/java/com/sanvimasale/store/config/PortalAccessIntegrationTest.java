package com.sanvimasale.store.config;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

import static org.assertj.core.api.Assertions.assertThat;

/** The server hands out the portal pages to anyone, and nothing more than that. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.security.jwt-secret=test-jwt-secret-for-local-tests-only-32-bytes-minimum",
                "app.security.bootstrap-admin-email=",
                "app.security.bootstrap-admin-password="
        })
class PortalAccessIntegrationTest {

    @LocalServerPort
    private int port;
    private final HttpClient client = HttpClient.newHttpClient();

    @Test
    void pagesOpenByTheirCleanAddressAndMayRunTheirOwnScripts() throws Exception {
        for (String path : new String[]{"/portal-check", "/portal-check/", "/portal-check/page"}) {
            HttpResponse<String> page = send("GET", path, null);
            assertThat(page.statusCode()).as(path).isEqualTo(200);
            assertThat(page.body()).contains("portal check");
            assertThat(page.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("default-src 'self'");
        }
        assertThat(send("GET", "/portal-check.txt", null).body()).contains("portal check data");
        assertThat(send("GET", "/no-such-page", null).statusCode()).isEqualTo(404);
    }

    @Test
    void openPagesDoNotOpenTheApi() throws Exception {
        HttpResponse<String> stock = send("GET", "/api/v1/inventory", null);
        assertThat(stock.statusCode()).isIn(401, 403);
        assertThat(stock.headers().firstValue("Content-Security-Policy").orElseThrow()).contains("default-src 'none'");
        assertThat(send("GET", "/actuator/env", null).statusCode()).isIn(401, 403);
        assertThat(send("POST", "/portal-check", null).statusCode()).isIn(401, 403);
    }

    /** Behind an HTTPS proxy the server's own pages arrive with an https Origin on a plain request. */
    @Test
    void theServersOwnPagesMaySignInButOtherSitesMayNot() throws Exception {
        // 401: the sign-in was read and rejected. 403: the caller was turned away first.
        assertThat(send("POST", "/api/v1/auth/login", "https://localhost:" + port).statusCode()).isEqualTo(401);
        assertThat(send("POST", "/api/v1/auth/login", "https://example.com").statusCode()).isEqualTo(403);
    }

    private HttpResponse<String> send(String method, String path, String origin) throws Exception {
        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json")
                .method(method, "POST".equals(method)
                        ? HttpRequest.BodyPublishers.ofString("{\"email\":\"nobody@example.com\",\"password\":\"Not-a-password-1\"}")
                        : HttpRequest.BodyPublishers.noBody());
        if (origin != null) {
            request.header("Origin", origin);
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.ofString());
    }
}
