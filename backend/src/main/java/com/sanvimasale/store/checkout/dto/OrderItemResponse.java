package com.sanvimasale.store.checkout.dto;

import java.math.BigDecimal;
import java.util.UUID;

public record OrderItemResponse(
        UUID productId,
        UUID variantId,
        String sku,
        String name,
        String variantTitle,
        int quantity,
        BigDecimal unitPrice,
        BigDecimal mrp,
        BigDecimal taxableValue,
        BigDecimal taxAmount,
        BigDecimal discountAmount,
        BigDecimal lineTotal,
        BigDecimal gstRate,
        String hsnCode,
        String currency
) {}
