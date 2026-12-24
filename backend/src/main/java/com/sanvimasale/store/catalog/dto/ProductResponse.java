package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CatalogStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public record ProductResponse(
        UUID id,
        UUID categoryId,
        String categoryName,
        String name,
        String slug,
        String description,
        String brand,
        CatalogStatus status,
        BigDecimal gstRate,
        String hsnCode,
        boolean gstInclusive,
        Map<String, Object> specifications,
        List<VariantResponse> variants,
        List<ImageResponse> images,
        BigDecimal startingPrice,
        int version,
        Instant createdAt,
        Instant updatedAt
) {}
