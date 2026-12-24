package com.sanvimasale.store.pricing;

import com.sanvimasale.store.pricing.dto.PriceBreakdown;
import com.sanvimasale.store.pricing.service.GstCalculator;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class GstCalculatorTest {

    private final GstCalculator calculator = new GstCalculator();

    @Test
    void inclusivePriceExtractsTaxableValueAndGst() {
        PriceBreakdown price = calculator.calculate(
                new BigDecimal("1500.00"), new BigDecimal("1180.00"), "INR",
                new BigDecimal("18.00"), "940360", true);
        assertThat(price.mrp()).isEqualByComparingTo("1500.00");
        assertThat(price.sellingPrice()).isEqualByComparingTo("1180.00");
        assertThat(price.discountAmount()).isEqualByComparingTo("320.00");
        assertThat(price.taxableValue()).isEqualByComparingTo("1000.00");
        assertThat(price.gstAmount()).isEqualByComparingTo("180.00");
        assertThat(price.gstInclusive()).isTrue();
    }

    @Test
    void exclusivePriceAddsGstOnTop() {
        PriceBreakdown price = calculator.calculate(
                new BigDecimal("1200.00"), new BigDecimal("1000.00"), "INR",
                new BigDecimal("18.00"), "940360", false);
        assertThat(price.taxableValue()).isEqualByComparingTo("1000.00");
        assertThat(price.gstAmount()).isEqualByComparingTo("180.00");
        assertThat(price.gstInclusive()).isFalse();
    }

    @Test
    void zeroGstProducesZeroTax() {
        PriceBreakdown price = calculator.calculate(
                new BigDecimal("100.00"), new BigDecimal("80.00"), "INR",
                BigDecimal.ZERO, null, true);
        assertThat(price.taxableValue()).isEqualByComparingTo("80.00");
        assertThat(price.gstAmount()).isEqualByComparingTo("0.00");
        assertThat(price.discountPercent()).isEqualByComparingTo("20.00");
    }
}
