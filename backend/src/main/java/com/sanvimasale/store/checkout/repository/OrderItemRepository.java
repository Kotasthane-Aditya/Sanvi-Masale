package com.sanvimasale.store.checkout.repository;

import com.sanvimasale.store.checkout.entity.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface OrderItemRepository extends JpaRepository<OrderItem, UUID> {
    List<OrderItem> findByOrderIdOrderByIdAsc(UUID orderId);
}
