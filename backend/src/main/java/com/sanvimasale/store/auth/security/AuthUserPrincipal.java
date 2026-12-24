package com.sanvimasale.store.auth.security;

import com.sanvimasale.store.auth.entity.User;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record AuthUserPrincipal(
        UUID id,
        String email,
        String status,
        boolean mustChangePassword,
        List<String> roles,
        String tokenJti,
        Instant tokenExpiresAt
) {
    public static AuthUserPrincipal from(User user, String tokenJti, Instant tokenExpiresAt) {
        return new AuthUserPrincipal(
                user.getId(),
                user.getEmail(),
                user.getStatus().name(),
                user.isMustChangePassword(),
                user.getRoles().stream().map(r -> r.getCode()).sorted().toList(),
                tokenJti,
                tokenExpiresAt
        );
    }
}
