package com.sanvimasale.store.auth;

import com.sanvimasale.store.auth.security.InMemoryRateLimitStore;
import com.sanvimasale.store.auth.security.LoginRateLimiter;
import com.sanvimasale.store.config.AuthProperties;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class LoginRateLimiterTest {

    private final AuthProperties props = new AuthProperties("test-jwt-secret-for-local-tests-only-32-bytes-minimum", "iss", "aud", 900, 604800, 5, 15, 2, 1, false, List.of(), false, "Lax", "", "");
    private final LoginRateLimiter limiter = new LoginRateLimiter(new InMemoryRateLimitStore(), props);

    @Test
    void enforcesPerAccountAndPerIpLimits() {
        assertThat(limiter.allowLogin("user@example.com", "192.0.2.1")).isTrue();
        assertThat(limiter.allowLogin("user@example.com", "192.0.2.1")).isTrue();
        assertThat(limiter.allowLogin("user@example.com", "192.0.2.1")).isFalse(); // account limit
        assertThat(limiter.allowLogin("other@example.com", "192.0.2.1")).isFalse(); // IP limit
        assertThat(limiter.allowLogin("user@example.com", "192.0.2.2")).isFalse(); // account limit across IPs
    }

    @Test
    void enforcesRefreshLimitPerIp() {
        assertThat(limiter.allowRefresh("192.0.2.10")).isTrue();
        assertThat(limiter.allowRefresh("192.0.2.10")).isFalse();
        assertThat(limiter.allowRefresh("192.0.2.11")).isTrue();
    }
}
