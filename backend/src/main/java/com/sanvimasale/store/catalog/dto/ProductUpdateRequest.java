package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CatalogStatus;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;

public record ProductUpdateRequest(
        @NotBlank @Size(max = 200) String name,
        @NotNull UUID categoryId,
        @Size(max = 5000) String description,
        @Size(max = 100) String brand,
        @NotNull @DecimalMin("0") @DecimalMax("100") @Digits(integer = 3, fraction = 2) BigDecimal gstRate,
        @Pattern(regexp = "^[0-9]{4,8}$") String hsnCode,
        Boolean gstInclusive,
        @NotNull CatalogStatus status,
        @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$") String slug,
        Map<String, Object> specifications,
        @NotNull Integer version
) {}
