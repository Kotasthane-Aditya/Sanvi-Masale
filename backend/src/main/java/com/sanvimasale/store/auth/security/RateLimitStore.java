package com.sanvimasale.store.auth.security;

import java.time.Duration;

/**
 * Abstraction for rate-limit counters. Swap the in-memory implementation for a
 * Redis-backed store in multi-instance deployments.
 */
public interface RateLimitStore {
    boolean tryAcquire(String key, int limit, Duration window);
}
