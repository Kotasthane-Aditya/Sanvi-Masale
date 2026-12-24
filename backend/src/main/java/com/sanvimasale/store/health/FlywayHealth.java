package com.sanvimasale.store.health;

public record FlywayHealth(String status, int appliedMigrations, String currentVersion) {
}
