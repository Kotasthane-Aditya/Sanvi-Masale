package com.sanvimasale.store.config;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.math.BigDecimal;

@Validated
@ConfigurationProperties(prefix = "app.checkout")
public record CheckoutProperties(
        @Digits(integer = 10, fraction = 2) BigDecimal flatShippingFee,
        @Digits(integer = 10, fraction = 2) BigDecimal freeShippingThreshold,
        boolean codEnabled
) {
    @Min(0)
    public BigDecimal flatShippingFee() { return flatShippingFee; }
}
