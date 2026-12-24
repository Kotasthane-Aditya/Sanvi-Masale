package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CatalogStatus;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;

public record VariantUpdateRequest(
        @NotBlank @Size(min = 3, max = 64) @Pattern(regexp = "^[A-Z0-9][A-Z0-9._-]{2,63}$") String sku,
        @NotBlank @Size(max = 200) String title,
        Map<String, String> attributes,
        @NotNull @DecimalMin(value = "0.0001") @Digits(integer = 15, fraction = 4) BigDecimal mrp,
        @NotNull @DecimalMin(value = "0.0001") @Digits(integer = 15, fraction = 4) BigDecimal sellingPrice,
        CatalogStatus status,
        String currency,
        @NotNull Integer version
) {}
