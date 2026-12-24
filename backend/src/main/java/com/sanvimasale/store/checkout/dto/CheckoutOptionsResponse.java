package com.sanvimasale.store.checkout.dto;

import java.math.BigDecimal;
import java.util.List;

public record CheckoutOptionsResponse(
        String currency,
        List<String> shippingMethods,
        BigDecimal flatShippingFee,
        BigDecimal freeShippingThreshold,
        List<String> paymentMethods
) {}
