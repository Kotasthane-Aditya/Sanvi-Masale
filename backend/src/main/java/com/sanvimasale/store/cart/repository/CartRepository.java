package com.sanvimasale.store.cart.repository;

import com.sanvimasale.store.cart.entity.Cart;
import com.sanvimasale.store.cart.entity.CartStatus;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Optional;
import java.util.UUID;

public interface CartRepository extends JpaRepository<Cart, UUID> {
    @EntityGraph(attributePaths = "items")
    Optional<Cart> findByCustomerIdAndStatus(UUID customerId, CartStatus status);

    /** Held until the transaction ends, so one customer's cart writes run one at a time. */
    @Query(value = "SELECT cast(pg_advisory_xact_lock(hashtextextended(cast(:customerId as text), 0)) as text)",
            nativeQuery = true)
    String lockForCustomer(@Param("customerId") UUID customerId);
}
