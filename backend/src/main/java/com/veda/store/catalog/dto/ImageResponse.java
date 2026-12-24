package com.veda.store.catalog.dto;

import java.util.UUID;

public record ImageResponse(
        UUID id,
        UUID productId,
        UUID variantId,
        String url,
        String altText,
        int sortOrder
) {}
