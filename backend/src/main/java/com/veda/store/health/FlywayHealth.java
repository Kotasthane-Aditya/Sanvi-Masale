package com.veda.store.health;

public record FlywayHealth(String status, int appliedMigrations, String currentVersion) {
}
