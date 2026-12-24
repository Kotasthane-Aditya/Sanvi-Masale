package com.veda.store.auth.repository;

import com.veda.store.auth.entity.RevokedAccessToken;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.UUID;

public interface RevokedAccessTokenRepository extends JpaRepository<RevokedAccessToken, UUID> {
    boolean existsByJtiAndExpiresAtAfter(String jti, Instant now);
    long deleteByExpiresAtBefore(Instant now);
}
