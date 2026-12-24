-- V1__baseline.sql
-- Phase 1 baseline. Flyway owns every schema change from this point forward.
-- Domain tables are introduced with the database design phase; this migration
-- establishes the migration history and the public schema explicitly.
CREATE SCHEMA IF NOT EXISTS public;
