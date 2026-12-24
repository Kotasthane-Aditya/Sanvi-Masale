-- V4__auth_constraints.sql
-- Additional data integrity constraints and cleanup index for auth hardening.

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_refresh_tokens_expires_after_created') THEN
        ALTER TABLE refresh_tokens
            ADD CONSTRAINT ck_refresh_tokens_expires_after_created CHECK (expires_at > created_at);
    END IF;
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'ck_revoked_access_tokens_expires_after_revoked') THEN
        ALTER TABLE revoked_access_tokens
            ADD CONSTRAINT ck_revoked_access_tokens_expires_after_revoked CHECK (expires_at >= revoked_at);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_login_activity_created_at ON login_activity (created_at DESC);
