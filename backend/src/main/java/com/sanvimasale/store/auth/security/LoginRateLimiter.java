package com.sanvimasale.store.auth.security;

import com.sanvimasale.store.config.AuthProperties;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Locale;

@Component
public class LoginRateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);

    private final RateLimitStore store;
    private final AuthProperties properties;

    public LoginRateLimiter(RateLimitStore store, AuthProperties properties) {
        this.store = store;
        this.properties = properties;
    }

    public boolean allowLogin(String email, String ip) {
        return allowAccountAndIp("login", email, ip, properties.loginRateLimitPerMinute());
    }

    public boolean allowRegister(String email, String ip) {
        return allowAccountAndIp("register", email, ip, properties.loginRateLimitPerMinute());
    }

    public boolean allowRefresh(String ip) {
        return store.tryAcquire("refresh:ip:" + ip, properties.refreshRateLimitPerMinute(), WINDOW);
    }

    private boolean allowAccountAndIp(String action, String email, String ip, int limit) {
        String account = (email == null ? "" : email.trim().toLowerCase(Locale.ROOT));
        return store.tryAcquire(action + ":acct:" + account, limit, WINDOW)
                && store.tryAcquire(action + ":ip:" + ip, limit, WINDOW);
    }
}
