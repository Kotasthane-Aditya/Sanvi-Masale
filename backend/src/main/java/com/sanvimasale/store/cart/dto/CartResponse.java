package com.sanvimasale.store.cart.dto;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CartResponse(
        UUID id,
        String status,
        String currency,
        List<CartItemResponse> items,
        int itemCount,
        BigDecimal subtotal,
        Instant updatedAt
) {}
