package com.sanvimasale.store.checkout.repository;

import com.sanvimasale.store.checkout.entity.Order;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface OrderRepository extends JpaRepository<Order, UUID> {
    Optional<Order> findByIdempotencyKey(String idempotencyKey);
    Optional<Order> findByOrderNumberAndCustomerId(String orderNumber, UUID customerId);
    List<Order> findByCustomerIdOrderByPlacedAtDesc(UUID customerId);
    Optional<Order> findByOrderNumber(String orderNumber);
    List<Order> findTop200ByOrderByPlacedAtDesc();
    List<Order> findTop200ByStatusInOrderByPlacedAtDesc(List<String> statuses);
    List<Order> findByStatusInOrderByPlacedAtDesc(List<String> statuses);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.orderNumber = :orderNumber")
    Optional<Order> findForUpdate(@Param("orderNumber") String orderNumber);
}
