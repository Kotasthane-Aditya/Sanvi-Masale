package com.sanvimasale.store.pricing.dto;

import java.math.BigDecimal;

public record PriceBreakdown(
        BigDecimal mrp,
        BigDecimal sellingPrice,
        BigDecimal discountAmount,
        BigDecimal discountPercent,
        boolean gstInclusive,
        BigDecimal gstRate,
        String hsnCode,
        BigDecimal taxableValue,
        BigDecimal gstAmount,
        String currency
) {}
