package com.sanvimasale.store.auth;

import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.entity.UserStatus;
import com.sanvimasale.store.auth.security.JwtService;
import com.sanvimasale.store.config.AuthProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "test-jwt-secret-for-local-tests-only-32-bytes-minimum";

    private final AuthProperties props = new AuthProperties(
            SECRET,
            "test-issuer",
            "test-audience",
            900,
            604800,
            5,
            15,
            10,
            30,
            false,
            List.of(),
            false,
            "Lax",
            "",
            ""
    );

    @Test
    void generatesAndParsesAccessToken() {
        JwtService service = new JwtService(props);
        User user = newUser();

        JwtService.AccessToken token = service.generateAccessToken(user);
        Claims claims = service.parseAccessToken(token.value());

        assertThat(claims.getSubject()).isEqualTo(user.getId().toString());
        assertThat(claims.get("email", String.class)).isEqualTo("test@example.com");
        assertThat(claims.get("roles")).asString().contains("CUSTOMER");
        assertThat(claims.get("token_type", String.class)).isEqualTo("access");
        assertThat(claims.get("ver", Integer.class)).isEqualTo(0);
        assertThat(claims.getAudience()).contains("test-audience");
        assertThat(claims.getIssuer()).isEqualTo("test-issuer");
        assertThat(token.jti()).isEqualTo(claims.getId());
    }

    @Test
    void rejectsShortSecret() {
        AuthProperties shortProps = new AuthProperties("short", "test-issuer", "test-audience", 900, 604800, 5, 15, 10, 30, false, List.of(), false, "Lax", "", "");
        assertThatThrownBy(() -> new JwtService(shortProps)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsWrongAudience() {
        JwtService service = new JwtService(props);
        String token = service.generateAccessToken(newUser()).value();
        AuthProperties other = new AuthProperties(SECRET, "test-issuer", "other-audience", 900, 604800, 5, 15, 10, 30, false, List.of(), false, "Lax", "", "");
        assertThatThrownBy(() -> new JwtService(other).parseAccessToken(token)).isInstanceOf(Exception.class);
    }

    @Test
    void rejectsWrongIssuer() {
        String token = new JwtService(props).generateAccessToken(newUser()).value();
        AuthProperties other = new AuthProperties(SECRET, "other-issuer", "test-audience", 900, 604800, 5, 15, 10, 30, false, List.of(), false, "Lax", "", "");
        assertThatThrownBy(() -> new JwtService(other).parseAccessToken(token)).isInstanceOf(Exception.class);
    }

    @Test
    void rejectsExpiredTamperedAndWrongTypeTokens() {
        JwtService service = new JwtService(props);
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();

        String expired = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer(props.jwtIssuer())
                .audience().add(props.jwtAudience()).and()
                .issuedAt(Date.from(now.minusSeconds(1200)))
                .expiration(Date.from(now.minusSeconds(60)))
                .claim("token_type", JwtService.TOKEN_TYPE_ACCESS)
                .claim("ver", 0)
                .signWith(key).compact();
        assertThatThrownBy(() -> service.parseAccessToken(expired)).isInstanceOf(Exception.class);

        String valid = service.generateAccessToken(newUser()).value();
        String tampered = valid.substring(0, valid.length() - 4) + "AAAA";
        assertThatThrownBy(() -> service.parseAccessToken(tampered)).isInstanceOf(Exception.class);

        String wrongType = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer(props.jwtIssuer())
                .audience().add(props.jwtAudience()).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(900)))
                .claim("token_type", "refresh")
                .claim("ver", 0)
                .signWith(key).compact();
        assertThatThrownBy(() -> service.parseAccessToken(wrongType)).isInstanceOf(Exception.class);

        String missingVersion = Jwts.builder()
                .id(UUID.randomUUID().toString())
                .subject(UUID.randomUUID().toString())
                .issuer(props.jwtIssuer())
                .audience().add(props.jwtAudience()).and()
                .issuedAt(Date.from(now))
                .expiration(Date.from(now.plusSeconds(900)))
                .claim("token_type", JwtService.TOKEN_TYPE_ACCESS)
                .signWith(key).compact();
        assertThatThrownBy(() -> service.parseAccessToken(missingVersion)).isInstanceOf(Exception.class);
    }

    private User newUser() {
        User user = new User();
        try {
            var f = User.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(user, UUID.randomUUID());
        } catch (Exception e) {
            throw new RuntimeException(e);
        }
        user.setEmail("test@example.com");
        user.setStatus(UserStatus.ACTIVE);
        Role role = new Role();
        role.setCode("CUSTOMER");
        role.setName("Customer");
        user.setRoles(Set.of(role));
        return user;
    }
}
