package com.sanvimasale.store.auth;

import com.sanvimasale.store.auth.security.ClientIpResolver;
import com.sanvimasale.store.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ClientIpResolverTest {

    private AuthProperties props(boolean trust, List<String> proxies) {
        return new AuthProperties("test-jwt-secret-for-local-tests-only-32-bytes-minimum", "iss", "aud", 900, 604800, 5, 15, 10, 30, trust, proxies, false, "Lax", "", "");
    }

    @Test
    void ignoresForwardedHeaderWhenUntrusted() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("198.51.100.10");
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.99");

        assertThat(new ClientIpResolver(props(false, List.of())).resolve(request)).isEqualTo("198.51.100.10");
        assertThat(new ClientIpResolver(props(true, List.of("10.0.0.5"))).resolve(request)).isEqualTo("198.51.100.10");
    }

    @Test
    void trustsForwardedHeaderOnlyFromConfiguredProxy() {
        HttpServletRequest request = mock(HttpServletRequest.class);
        when(request.getRemoteAddr()).thenReturn("10.0.0.5");
        when(request.getHeader("X-Forwarded-For")).thenReturn("203.0.113.99, 198.51.100.7");

        assertThat(new ClientIpResolver(props(true, List.of("10.0.0.0/8"))).resolve(request)).isEqualTo("198.51.100.7");
    }
}
