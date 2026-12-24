package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CategoryStatus;

import java.time.Instant;
import java.util.UUID;

public record CategoryResponse(
        UUID id,
        UUID parentId,
        String name,
        String slug,
        String description,
        CategoryStatus status,
        int sortOrder,
        int version,
        Instant createdAt,
        Instant updatedAt
) {}
