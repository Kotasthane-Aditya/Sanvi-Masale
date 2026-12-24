package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CategoryStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record CategoryUpdateRequest(
        @NotBlank @Size(max = 150) String name,
        UUID parentId,
        @Size(max = 1000) String description,
        @NotNull CategoryStatus status,
        @NotNull @Min(0) Integer sortOrder,
        @Pattern(regexp = "^[a-z0-9]+(?:-[a-z0-9]+)*$") String slug,
        @NotNull Integer version
) {}
