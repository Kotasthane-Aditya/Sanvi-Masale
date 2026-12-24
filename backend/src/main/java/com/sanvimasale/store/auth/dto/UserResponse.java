package com.sanvimasale.store.auth.dto;

import java.util.List;
import java.util.UUID;

public record UserResponse(
        UUID id,
        String email,
        String firstName,
        String lastName,
        String phone,
        String status,
        boolean mustChangePassword,
        List<String> roles
) {}
