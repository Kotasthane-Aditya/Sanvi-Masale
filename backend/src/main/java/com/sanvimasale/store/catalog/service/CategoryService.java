package com.sanvimasale.store.catalog.service;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.catalog.dto.CategoryRequest;
import com.sanvimasale.store.catalog.dto.CategoryResponse;
import com.sanvimasale.store.catalog.dto.CategoryStatusChangeRequest;
import com.sanvimasale.store.catalog.dto.CategoryTreeNode;
import com.sanvimasale.store.catalog.dto.CategoryUpdateRequest;
import com.sanvimasale.store.catalog.entity.Category;
import com.sanvimasale.store.catalog.entity.CategoryStatus;
import com.sanvimasale.store.catalog.exception.CatalogException;
import com.sanvimasale.store.catalog.repository.CategoryRepository;
import com.sanvimasale.store.catalog.repository.ProductRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CategoryService {

    private static final UUID ROOT_KEY = new UUID(0L, 0L);

    private final CategoryRepository categoryRepository;
    private final ProductRepository productRepository;
    private final CatalogValidator validator;
    private final CatalogAuditService audit;

    public CategoryService(CategoryRepository categoryRepository, ProductRepository productRepository,
                           CatalogValidator validator, CatalogAuditService audit) {
        this.categoryRepository = categoryRepository;
        this.productRepository = productRepository;
        this.validator = validator;
        this.audit = audit;
    }

    @Transactional(readOnly = true)
    public List<CategoryResponse> listAdmin() {
        return categoryRepository.findAllByOrderBySortOrderAscNameAsc().stream()
                .filter(c -> c.getDeletedAt() == null)
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CategoryTreeNode> publicTree() {
        List<Category> active = categoryRepository.findAllByOrderBySortOrderAscNameAsc().stream()
                .filter(c -> c.getDeletedAt() == null && c.getStatus() == CategoryStatus.ACTIVE)
                .toList();
        java.util.Set<UUID> activeIds = new java.util.HashSet<>();
        for (Category category : active) activeIds.add(category.getId());
        Map<UUID, List<Category>> childrenByParent = new HashMap<>();
        for (Category category : active) {
            // Hide categories whose parent exists but is not active/deleted.
            if (category.getParentId() != null && !activeIds.contains(category.getParentId())) {
                continue;
            }
            UUID parentKey = category.getParentId() == null ? ROOT_KEY : category.getParentId();
            childrenByParent.computeIfAbsent(parentKey, k -> new ArrayList<>()).add(category);
        }
        return buildNodes(ROOT_KEY, childrenByParent, new java.util.HashSet<>());
    }

    @Transactional(readOnly = true)
    public CategoryResponse getAdmin(UUID id) {
        return toResponse(activeCategory(id));
    }

    @Transactional(readOnly = true)
    public CategoryTreeNode getPublic(UUID id) {
        Category category = activeCategory(id);
        if (category.getStatus() != CategoryStatus.ACTIVE) {
            validator.notFound("Category", id);
        }
        Map<UUID, List<Category>> childrenByParent = new HashMap<>();
        for (Category candidate : categoryRepository.findByParentIdAndDeletedAtIsNull(id)) {
            if (candidate.getStatus() == CategoryStatus.ACTIVE) {
                childrenByParent.computeIfAbsent(id, k -> new ArrayList<>()).add(candidate);
            }
        }
        return new CategoryTreeNode(category.getId(), category.getParentId(), category.getName(),
                category.getSlug(), category.getDescription(), category.getSortOrder(),
                buildNodes(id, childrenByParent, new java.util.HashSet<>(java.util.Set.of(id))));
    }

    @Transactional
    public CategoryResponse create(CategoryRequest request, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        String slug = validator.slug(request.slug(), request.name(), 160);
        if (categoryRepository.existsBySlugAndDeletedAtIsNull(slug)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict", "Category slug already exists: " + slug);
        }
        validateParent(request.parentId(), null);
        Category category = new Category();
        category.setName(request.name().trim());
        category.setSlug(slug);
        category.setDescription(request.description());
        category.setParentId(request.parentId());
        category.setStatus(request.status());
        category.setSortOrder(request.sortOrder());
        category = categoryRepository.save(category);
        audit.audit(principal, "CATALOG_CATEGORY_CREATED", "CATEGORY", category.getId().toString(),
                Map.of("slug", slug, "status", category.getStatus().name()), httpRequest);
        return toResponse(category);
    }

    @Transactional
    public CategoryResponse update(UUID id, CategoryUpdateRequest request, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Category category = activeCategory(id);
        validator.version(request.version(), category.getVersion());
        String slug = validator.slug(request.slug(), request.name(), 160);
        if (categoryRepository.existsBySlugAndDeletedAtIsNullAndIdNot(slug, id)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict", "Category slug already exists: " + slug);
        }
        validateParent(request.parentId(), id);
        category.setName(request.name().trim());
        category.setSlug(slug);
        category.setDescription(request.description());
        category.setParentId(request.parentId());
        category.setStatus(request.status());
        category.setSortOrder(request.sortOrder());
        category = categoryRepository.saveAndFlush(category);
        audit.audit(principal, "CATALOG_CATEGORY_UPDATED", "CATEGORY", id.toString(),
                Map.of("slug", slug, "status", category.getStatus().name(), "version", category.getVersion()), httpRequest);
        return toResponse(category);
    }

    @Transactional
    public CategoryResponse changeStatus(UUID id, CategoryStatusChangeRequest request,
                                         AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Category category = activeCategory(id);
        validator.version(request.version(), category.getVersion());
        category.setStatus(request.status());
        category = categoryRepository.saveAndFlush(category);
        audit.audit(principal, "CATALOG_CATEGORY_STATUS_CHANGED", "CATEGORY", id.toString(),
                Map.of("status", category.getStatus().name(), "version", category.getVersion()), httpRequest);
        return toResponse(category);
    }

    @Transactional
    public void delete(UUID id, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Category category = activeCategory(id);
        if (categoryRepository.existsByParentIdAndDeletedAtIsNull(id)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict",
                    "Cannot delete a category that has child categories.");
        }
        if (productRepository.existsByCategoryIdAndDeletedAtIsNull(id)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict",
                    "Cannot delete a category that has products.");
        }
        category.setDeletedAt(Instant.now());
        categoryRepository.saveAndFlush(category);
        audit.audit(principal, "CATALOG_CATEGORY_DELETED", "CATEGORY", id.toString(),
                Map.of("slug", category.getSlug()), httpRequest);
    }

    private void validateParent(UUID parentId, UUID selfId) {
        if (parentId == null) return;
        if (parentId.equals(selfId)) {
            throw validator.badRequest("parentId", "A category cannot be its own parent.");
        }
        Category cursor = categoryRepository.findById(parentId)
                .filter(c -> c.getDeletedAt() == null)
                .orElseThrow(() -> validator.badRequest("parentId", "Parent category does not exist."));
        java.util.Set<UUID> seen = new java.util.HashSet<>();
        while (cursor != null) {
            if (!seen.add(cursor.getId()) || cursor.getId().equals(selfId)) {
                throw validator.badRequest("parentId", "Category hierarchy cannot contain a cycle.");
            }
            if (cursor.getParentId() == null) break;
            cursor = categoryRepository.findById(cursor.getParentId())
                    .filter(c -> c.getDeletedAt() == null)
                    .orElse(null);
        }
    }

    private Category activeCategory(UUID id) {
        return categoryRepository.findById(id)
                .filter(c -> c.getDeletedAt() == null)
                .orElseThrow(() -> {
                    validator.notFound("Category", id);
                    return new IllegalStateException();
                });
    }

    private List<CategoryTreeNode> buildNodes(UUID parentId, Map<UUID, List<Category>> childrenByParent,
                                              java.util.Set<UUID> visited) {
        List<Category> children = childrenByParent.getOrDefault(parentId, List.of());
        List<CategoryTreeNode> nodes = new ArrayList<>();
        for (Category child : children) {
            if (!visited.add(child.getId())) continue;
            nodes.add(new CategoryTreeNode(child.getId(), child.getParentId(), child.getName(), child.getSlug(),
                    child.getDescription(), child.getSortOrder(),
                    buildNodes(child.getId(), childrenByParent, visited)));
        }
        nodes.sort(Comparator.comparingInt(CategoryTreeNode::sortOrder).thenComparing(CategoryTreeNode::name));
        return nodes;
    }

    private CategoryResponse toResponse(Category category) {
        return new CategoryResponse(category.getId(), category.getParentId(), category.getName(),
                category.getSlug(), category.getDescription(), category.getStatus(),
                category.getSortOrder(), category.getVersion(), category.getCreatedAt(), category.getUpdatedAt());
    }
}
