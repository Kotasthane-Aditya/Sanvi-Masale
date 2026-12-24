package com.sanvimasale.store.catalog.controller;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.catalog.dto.CategoryRequest;
import com.sanvimasale.store.catalog.dto.CategoryResponse;
import com.sanvimasale.store.catalog.dto.CategoryStatusChangeRequest;
import com.sanvimasale.store.catalog.dto.CategoryUpdateRequest;
import com.sanvimasale.store.catalog.service.CategoryService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/catalog/categories")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS')")
public class AdminCategoryController {

    private final CategoryService categoryService;

    public AdminCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @PreAuthorize("hasAuthority('catalog:read')")
    public List<CategoryResponse> list() {
        return categoryService.listAdmin();
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAuthority('catalog:read')")
    public CategoryResponse get(@PathVariable UUID id) {
        return categoryService.getAdmin(id);
    }

    @PostMapping
    @PreAuthorize("hasAuthority('catalog:write')")
    public ResponseEntity<CategoryResponse> create(@Valid @RequestBody CategoryRequest request,
                                                   @AuthenticationPrincipal AuthUserPrincipal principal,
                                                   HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(categoryService.create(request, principal, httpRequest));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAuthority('catalog:write')")
    public CategoryResponse update(@PathVariable UUID id,
                                   @Valid @RequestBody CategoryUpdateRequest request,
                                   @AuthenticationPrincipal AuthUserPrincipal principal,
                                   HttpServletRequest httpRequest) {
        return categoryService.update(id, request, principal, httpRequest);
    }

    @PatchMapping("/{id}/status")
    @PreAuthorize("hasAuthority('catalog:publish')")
    public CategoryResponse changeStatus(@PathVariable UUID id,
                                         @Valid @RequestBody CategoryStatusChangeRequest request,
                                         @AuthenticationPrincipal AuthUserPrincipal principal,
                                         HttpServletRequest httpRequest) {
        return categoryService.changeStatus(id, request, principal, httpRequest);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasAuthority('catalog:delete')")
    public ResponseEntity<Void> delete(@PathVariable UUID id,
                                       @AuthenticationPrincipal AuthUserPrincipal principal,
                                       HttpServletRequest httpRequest) {
        categoryService.delete(id, principal, httpRequest);
        return ResponseEntity.noContent().build();
    }
}
