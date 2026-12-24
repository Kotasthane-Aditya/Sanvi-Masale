package com.sanvimasale.store.auth.service;

import com.sanvimasale.store.auth.entity.RevokedAccessToken;
import com.sanvimasale.store.auth.repository.RevokedAccessTokenRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.UUID;

@Service
public class AccessTokenRevocationService {

    private final RevokedAccessTokenRepository repository;

    public AccessTokenRevocationService(RevokedAccessTokenRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public boolean isRevoked(String jti) {
        if (jti == null || jti.isBlank()) return true;
        return repository.existsByJtiAndExpiresAtAfter(jti, Instant.now());
    }

    @Transactional
    public void revoke(String jti, UUID userId, Instant expiresAt, String reason) {
        if (jti == null || jti.isBlank() || expiresAt == null || expiresAt.isBefore(Instant.now())) {
            return;
        }
        if (repository.existsByJtiAndExpiresAtAfter(jti, Instant.now())) {
            return;
        }
        RevokedAccessToken token = new RevokedAccessToken();
        token.setJti(jti);
        token.setUserId(userId);
        token.setExpiresAt(expiresAt);
        token.setRevokedAt(Instant.now());
        token.setReason(reason);
        repository.save(token);
    }

    @Transactional
    public void cleanupExpired() {
        repository.deleteByExpiresAtBefore(Instant.now());
    }
}
