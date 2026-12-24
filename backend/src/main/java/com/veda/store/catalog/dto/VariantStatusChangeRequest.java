package com.veda.store.catalog.dto;

import com.veda.store.catalog.entity.CatalogStatus;
import jakarta.validation.constraints.NotNull;

public record VariantStatusChangeRequest(
        @NotNull CatalogStatus status,
        @NotNull Integer version
) {}
