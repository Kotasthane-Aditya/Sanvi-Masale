package com.sanvimasale.store.checkout.dto;

import java.time.Instant;

public record OrderStatusHistoryResponse(
        String fromStatus,
        String toStatus,
        String actorType,
        String reason,
        Instant createdAt
) {}
