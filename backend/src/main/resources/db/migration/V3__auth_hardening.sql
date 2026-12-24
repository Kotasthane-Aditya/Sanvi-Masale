-- V3__auth_hardening.sql
-- Phase 5.1 security hardening: token versioning, password-change requirement,
-- revoked access tokens, and stronger constraints.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS token_version INTEGER NOT NULL DEFAULT 0;

ALTER TABLE users
    ADD CONSTRAINT ck_users_failed_login_attempts_non_negative CHECK (failed_login_attempts >= 0),
    ADD CONSTRAINT ck_users_token_version_non_negative CHECK (token_version >= 0);

CREATE TABLE IF NOT EXISTS revoked_access_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    jti VARCHAR(64) NOT NULL,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    reason VARCHAR(100)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_revoked_access_tokens_jti ON revoked_access_tokens (jti);
CREATE INDEX IF NOT EXISTS idx_revoked_access_tokens_expires_at ON revoked_access_tokens (expires_at);
CREATE INDEX IF NOT EXISTS idx_revoked_access_tokens_user_id ON revoked_access_tokens (user_id);
