package com.sanvimasale.store.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

@Validated
@ConfigurationProperties(prefix = "app.security")
public record AuthProperties(
        @NotBlank String jwtSecret,
        @NotBlank String jwtIssuer,
        @NotBlank String jwtAudience,
        @Min(60) long accessTokenTtlSeconds,
        @Min(300) long refreshTokenTtlSeconds,
        @Min(1) int maxFailedLoginAttempts,
        @Min(1) long lockoutMinutes,
        @Min(1) int loginRateLimitPerMinute,
        @Min(1) int refreshRateLimitPerMinute,
        boolean trustForwardedHeaders,
        List<String> trustedProxyIps,
        boolean refreshCookieSecure,
        @NotBlank String refreshCookieSameSite,
        String bootstrapAdminEmail,
        String bootstrapAdminPassword
) {}
