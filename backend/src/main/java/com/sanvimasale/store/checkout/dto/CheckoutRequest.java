package com.sanvimasale.store.checkout.dto;

import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

public record CheckoutRequest(
        @NotNull UUID addressId,
        @NotNull String shippingMethod,
        @NotNull String paymentMethod,
        /** The total the customer was shown. When sent, the order is refused if the real total differs. */
        BigDecimal expectedTotal
) {}
