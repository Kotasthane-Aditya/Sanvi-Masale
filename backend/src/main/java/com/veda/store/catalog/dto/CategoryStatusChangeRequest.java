package com.veda.store.catalog.dto;

import com.veda.store.catalog.entity.CategoryStatus;
import jakarta.validation.constraints.NotNull;

public record CategoryStatusChangeRequest(
        @NotNull CategoryStatus status,
        @NotNull Integer version
) {}
