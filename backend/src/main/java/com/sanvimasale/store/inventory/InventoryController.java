package com.sanvimasale.store.inventory;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.fulfilment.FulfilmentException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/inventory")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS', 'WAREHOUSE_MANAGER', 'WAREHOUSE_ASSOCIATE')")
public class InventoryController {

    public record ReceiveRequest(@NotNull @Min(1) @Max(100000) Integer quantity, @Size(max = 255) String note) {}

    public record CountRequest(@NotNull @Min(0) @Max(1000000) Integer onHand,
                               @NotNull @Min(0) @Max(100000) Integer reorderLevel,
                               @Size(max = 255) String note) {}

    private final InventoryRepository inventory;

    public InventoryController(InventoryRepository inventory) {
        this.inventory = inventory;
    }

    @GetMapping
    public List<InventoryRow> list() {
        return inventory.findAll();
    }

    @PostMapping("/{variantId}/receive")
    @Transactional
    public List<InventoryRow> receive(@PathVariable UUID variantId, @Valid @RequestBody ReceiveRequest request,
                                      @AuthenticationPrincipal AuthUserPrincipal principal) {
        requireVariant(variantId);
        inventory.receive(variantId, request.quantity());
        inventory.recordMovement(variantId, "RECEIPT", request.quantity(), null, request.note(), principal.id());
        return inventory.findAll();
    }

    @PutMapping("/{variantId}")
    @Transactional
    public List<InventoryRow> count(@PathVariable UUID variantId, @Valid @RequestBody CountRequest request,
                                    @AuthenticationPrincipal AuthUserPrincipal principal) {
        requireVariant(variantId);
        if (!inventory.setStock(variantId, request.onHand(), request.reorderLevel())) {
            throw new FulfilmentException(HttpStatus.CONFLICT,
                    "Stock cannot be lower than the quantity reserved by open orders.");
        }
        inventory.recordMovement(variantId, "ADJUSTMENT", request.onHand(), null, request.note(), principal.id());
        return inventory.findAll();
    }

    private void requireVariant(UUID variantId) {
        if (!inventory.variantExists(variantId)) {
            throw new FulfilmentException(HttpStatus.NOT_FOUND, "Product variant not found.");
        }
    }
}
