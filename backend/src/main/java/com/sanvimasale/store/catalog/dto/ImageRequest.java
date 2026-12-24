package com.sanvimasale.store.catalog.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record ImageRequest(
        @NotBlank @Size(max = 1024) String url,
        @Size(max = 255) String altText,
        UUID variantId,
        @NotNull @Min(0) Integer sortOrder
) {}
