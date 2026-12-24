package com.sanvimasale.store.pricing.service;

import com.sanvimasale.store.pricing.dto.PriceBreakdown;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class GstCalculator {

    private static final int MONEY_SCALE = 2;

    public PriceBreakdown calculate(BigDecimal mrp, BigDecimal sellingPrice, String currency,
                                    BigDecimal gstRate, String hsnCode, boolean gstInclusive) {
        BigDecimal mrpDisplay = scale(mrp);
        BigDecimal price = scale(sellingPrice);
        BigDecimal rate = gstRate == null ? BigDecimal.ZERO : gstRate.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
        BigDecimal discount = mrpDisplay.subtract(price).max(BigDecimal.ZERO);
        BigDecimal discountPercent = mrpDisplay.compareTo(BigDecimal.ZERO) == 0
                ? BigDecimal.ZERO
                : discount.multiply(BigDecimal.valueOf(100))
                        .divide(mrpDisplay, MONEY_SCALE, RoundingMode.HALF_UP);

        BigDecimal divisor = BigDecimal.ONE.add(rate.divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));
        BigDecimal taxableValue = gstInclusive
                ? price.divide(divisor, MONEY_SCALE, RoundingMode.HALF_UP)
                : price;
        BigDecimal gstAmount = gstInclusive
                ? price.subtract(taxableValue)
                : scale(price.multiply(rate).divide(BigDecimal.valueOf(100), 6, RoundingMode.HALF_UP));

        return new PriceBreakdown(mrpDisplay, price, discount, discountPercent,
                gstInclusive, rate, hsnCode, taxableValue, gstAmount, currency);
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(MONEY_SCALE, RoundingMode.HALF_UP);
    }
}
