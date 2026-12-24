package com.sanvimasale.store.catalog.repository;

import com.sanvimasale.store.catalog.entity.CatalogStatus;
import com.sanvimasale.store.catalog.entity.ProductVariant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface ProductVariantRepository extends JpaRepository<ProductVariant, UUID> {

    List<ProductVariant> findByProductIdAndDeletedAtIsNullOrderBySkuAsc(UUID productId);

    List<ProductVariant> findByProductIdInAndDeletedAtIsNull(List<UUID> productIds);

    List<ProductVariant> findByProductIdInAndStatusAndDeletedAtIsNull(List<UUID> productIds, CatalogStatus status);

    boolean existsBySkuAndDeletedAtIsNull(String sku);

    boolean existsBySkuAndDeletedAtIsNullAndIdNot(String sku, UUID id);

    boolean existsByProductIdAndStatusAndDeletedAtIsNull(UUID productId, CatalogStatus status);
}
