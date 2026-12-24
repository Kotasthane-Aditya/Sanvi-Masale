package com.veda.store.checkout.repository;

import com.veda.store.checkout.entity.CustomerAddress;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddress, UUID> {
    List<CustomerAddress> findByUserIdOrderByIsDefaultDescCreatedAtDesc(UUID userId);
    Optional<CustomerAddress> findByUserIdAndIsDefaultTrue(UUID userId);
}
