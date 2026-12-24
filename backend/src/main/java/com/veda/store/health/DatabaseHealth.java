package com.veda.store.health;

public record DatabaseHealth(String status, long latencyMs, String message) {
}
