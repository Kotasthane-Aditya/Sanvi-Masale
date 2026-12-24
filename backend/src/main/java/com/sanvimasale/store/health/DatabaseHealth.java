package com.sanvimasale.store.health;

public record DatabaseHealth(String status, long latencyMs, String message) {
}
