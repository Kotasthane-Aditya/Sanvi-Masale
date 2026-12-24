package com.sanvimasale.store.inventory;

import java.util.UUID;

public record InventoryRow(
        UUID variantId,
        String sku,
        String productName,
        String variantTitle,
        String imageUrl,
        int onHand,
        int reserved,
        int available,
        int reorderLevel,
        boolean lowStock
) {}
