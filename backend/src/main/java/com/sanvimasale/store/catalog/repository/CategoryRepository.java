package com.sanvimasale.store.catalog.repository;

import com.sanvimasale.store.catalog.entity.Category;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface CategoryRepository extends JpaRepository<Category, UUID> {

    List<Category> findAllByOrderBySortOrderAscNameAsc();

    List<Category> findByParentIdAndDeletedAtIsNull(UUID parentId);

    boolean existsByParentIdAndDeletedAtIsNull(UUID parentId);

    boolean existsBySlugAndDeletedAtIsNull(String slug);

    boolean existsBySlugAndDeletedAtIsNullAndIdNot(String slug, UUID id);
}
