package com.sanvimasale.store.cart.repository;

import com.sanvimasale.store.cart.entity.CartItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CartItemRepository extends JpaRepository<CartItem, UUID> {
    Optional<CartItem> findByCartIdAndVariantId(UUID cartId, UUID variantId);
    List<CartItem> findByCartIdOrderByCreatedAtAsc(UUID cartId);
}
