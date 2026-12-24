package com.sanvimasale.store.checkout.dto;

import java.util.UUID;

public record AddressResponse(
        UUID id,
        String label,
        String fullName,
        String phone,
        String line1,
        String line2,
        String city,
        String state,
        String postalCode,
        String country,
        boolean isDefault
) {}
