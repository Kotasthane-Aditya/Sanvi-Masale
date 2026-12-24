package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CatalogStatus;
import com.sanvimasale.store.pricing.dto.PriceBreakdown;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record VariantResponse(
        UUID id,
        UUID productId,
        String sku,
        String title,
        Map<String, String> attributes,
        PriceBreakdown price,
        CatalogStatus status,
        int version,
        Instant createdAt,
        Instant updatedAt,
        boolean inStock
) {}
