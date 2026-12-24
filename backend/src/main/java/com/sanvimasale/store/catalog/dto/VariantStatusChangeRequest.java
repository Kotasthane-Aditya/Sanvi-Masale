package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CatalogStatus;
import jakarta.validation.constraints.NotNull;

public record VariantStatusChangeRequest(
        @NotNull CatalogStatus status,
        @NotNull Integer version
) {}
