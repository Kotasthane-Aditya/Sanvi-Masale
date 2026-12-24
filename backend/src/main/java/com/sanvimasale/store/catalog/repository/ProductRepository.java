package com.sanvimasale.store.catalog.repository;

import com.sanvimasale.store.catalog.entity.Product;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface ProductRepository extends JpaRepository<Product, UUID>, JpaSpecificationExecutor<Product> {

    boolean existsBySlugAndDeletedAtIsNull(String slug);

    boolean existsBySlugAndDeletedAtIsNullAndIdNot(String slug, UUID id);

    java.util.Optional<Product> findBySlugAndDeletedAtIsNull(String slug);

    boolean existsByCategoryIdAndDeletedAtIsNull(UUID categoryId);

    @Query("SELECT p FROM Product p WHERE p.id IN :ids AND p.deletedAt IS NULL")
    List<Product> findAllByIdInActive(@Param("ids") List<UUID> ids);
}
