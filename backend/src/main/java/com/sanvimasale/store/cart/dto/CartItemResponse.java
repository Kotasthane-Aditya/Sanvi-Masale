package com.sanvimasale.store.cart.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record CartItemResponse(
        UUID itemId,
        UUID productId,
        String productName,
        String productSlug,
        UUID variantId,
        String sku,
        String variantTitle,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal lineTotal,
        String currency,
        String imageUrl,
        boolean available
) {}
