package com.sanvimasale.store.auth.security;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class InMemoryRateLimitStore implements RateLimitStore {

    private final Map<String, Deque<Long>> attempts = new ConcurrentHashMap<>();

    @Override
    public synchronized boolean tryAcquire(String key, int limit, Duration window) {
        long now = Instant.now().toEpochMilli();
        long windowStart = now - window.toMillis();
        Deque<Long> deque = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        while (!deque.isEmpty() && deque.peekFirst() < windowStart) {
            deque.removeFirst();
        }
        if (deque.size() >= limit) {
            return false;
        }
        deque.addLast(now);
        if (attempts.size() > 10_000) {
            attempts.entrySet().removeIf(e -> e.getValue().isEmpty());
        }
        return true;
    }
}
