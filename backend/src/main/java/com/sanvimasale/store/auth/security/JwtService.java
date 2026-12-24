package com.sanvimasale.store.auth.security;

import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.config.AuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

@Service
public class JwtService {

    public static final String TOKEN_TYPE_ACCESS = "access";

    private final AuthProperties properties;
    private final SecretKey key;

    public JwtService(AuthProperties properties) {
        this.properties = properties;
        byte[] secret = properties.jwtSecret().getBytes(StandardCharsets.UTF_8);
        if (secret.length < 32) {
            throw new IllegalArgumentException("JWT_SECRET must be at least 32 bytes");
        }
        this.key = Keys.hmacShaKeyFor(secret);
    }

    public AccessToken generateAccessToken(User user) {
        Instant now = Instant.now();
        Instant expiresAt = now.plusSeconds(properties.accessTokenTtlSeconds());
        String jti = UUID.randomUUID().toString();
        List<String> roles = user.getRoles().stream().map(Role::getCode).sorted().toList();
        String token = Jwts.builder()
                .id(jti)
                .subject(user.getId().toString())
                .issuer(properties.jwtIssuer())
                .audience().add(properties.jwtAudience()).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiresAt))
                .claim("email", user.getEmail())
                .claim("roles", roles)
                .claim("token_type", TOKEN_TYPE_ACCESS)
                .claim("ver", user.getTokenVersion())
                .signWith(key)
                .compact();
        return new AccessToken(token, jti, expiresAt);
    }

    public Claims parseAccessToken(String token) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .requireIssuer(properties.jwtIssuer())
                .requireAudience(properties.jwtAudience())
                .build()
                .parseSignedClaims(token)
                .getPayload();
        String tokenType = claims.get("token_type", String.class);
        if (!TOKEN_TYPE_ACCESS.equals(tokenType)) {
            throw new io.jsonwebtoken.JwtException("Invalid token type");
        }
        if (claims.getSubject() == null || claims.getId() == null || claims.get("ver", Integer.class) == null) {
            throw new io.jsonwebtoken.JwtException("Missing token claims");
        }
        return claims;
    }

    public long accessTokenTtlSeconds() {
        return properties.accessTokenTtlSeconds();
    }

    public record AccessToken(String value, String jti, Instant expiresAt) {}
}
