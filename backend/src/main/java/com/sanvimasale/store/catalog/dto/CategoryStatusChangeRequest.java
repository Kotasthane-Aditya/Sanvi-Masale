package com.sanvimasale.store.catalog.dto;

import com.sanvimasale.store.catalog.entity.CategoryStatus;
import jakarta.validation.constraints.NotNull;

public record CategoryStatusChangeRequest(
        @NotNull CategoryStatus status,
        @NotNull Integer version
) {}
