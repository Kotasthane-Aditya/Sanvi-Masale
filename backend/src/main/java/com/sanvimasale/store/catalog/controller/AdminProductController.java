package com.sanvimasale.store.catalog.controller;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.catalog.dto.ImageRequest;
import com.sanvimasale.store.catalog.dto.ImageResponse;
import com.sanvimasale.store.catalog.dto.ProductRequest;
import com.sanvimasale.store.catalog.dto.ProductResponse;
import com.sanvimasale.store.catalog.dto.ProductStatusChangeRequest;
import com.sanvimasale.store.catalog.dto.ProductUpdateRequest;
import com.sanvimasale.store.catalog.dto.VariantRequest;
import com.sanvimasale.store.catalog.dto.VariantResponse;
import com.sanvimasale.store.catalog.dto.VariantStatusChangeRequest;
import com.sanvimasale.store.catalog.dto.VariantUpdateRequest;
import com.sanvimasale.store.catalog.entity.CatalogStatus;
import com.sanvimasale.store.catalog.service.ProductService;
import com.sanvimasale.store.common.PageResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/admin/catalog")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN_OPS')")
public class AdminProductController {

    private final ProductService productService;

    public AdminProductController(ProductService productService) {
        this.productService = productService;
    }

    @GetMapping("/products")
    @PreAuthorize("hasAuthority('catalog:read')")
    public PageResponse<ProductResponse> list(
            @RequestParam(required = false) CatalogStatus status,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return productService.listAdmin(status, categoryId, q, page, size);
    }

    @GetMapping("/products/{id}")
    @PreAuthorize("hasAuthority('catalog:read')")
    public ProductResponse get(@PathVariable UUID id) {
        return productService.getAdmin(id);
    }

    @PostMapping("/products")
    @PreAuthorize("hasAuthority('catalog:write')")
    public ResponseEntity<ProductResponse> create(@Valid @RequestBody ProductRequest request,
                                                  @AuthenticationPrincipal AuthUserPrincipal principal,
                                                  HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.create(request, principal, httpRequest));
    }

    @PutMapping("/products/{id}")
    @PreAuthorize("hasAuthority('catalog:write')")
    public ProductResponse update(@PathVariable UUID id,
                                  @Valid @RequestBody ProductUpdateRequest request,
                                  @AuthenticationPrincipal AuthUserPrincipal principal,
                                  HttpServletRequest httpRequest) {
        return productService.update(id, request, principal, httpRequest);
    }

    @PatchMapping("/products/{id}/status")
    @PreAuthorize("hasAuthority('catalog:publish')")
    public ProductResponse changeStatus(@PathVariable UUID id,
                                        @Valid @RequestBody ProductStatusChangeRequest request,
                                        @AuthenticationPrincipal AuthUserPrincipal principal,
                                        HttpServletRequest httpRequest) {
        return productService.changeStatus(id, request, principal, httpRequest);
    }

    @DeleteMapping("/products/{id}")
    @PreAuthorize("hasAuthority('catalog:delete')")
    public ResponseEntity<Void> delete(@PathVariable UUID id,
                                       @AuthenticationPrincipal AuthUserPrincipal principal,
                                       HttpServletRequest httpRequest) {
        productService.delete(id, principal, httpRequest);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/products/{productId}/variants")
    @PreAuthorize("hasAuthority('catalog:write')")
    public ResponseEntity<VariantResponse> addVariant(@PathVariable UUID productId,
                                                      @Valid @RequestBody VariantRequest request,
                                                      @AuthenticationPrincipal AuthUserPrincipal principal,
                                                      HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.addVariant(productId, request, principal, httpRequest));
    }

    @PutMapping("/variants/{variantId}")
    @PreAuthorize("hasAuthority('catalog:write')")
    public VariantResponse updateVariant(@PathVariable UUID variantId,
                                         @Valid @RequestBody VariantUpdateRequest request,
                                         @AuthenticationPrincipal AuthUserPrincipal principal,
                                         HttpServletRequest httpRequest) {
        return productService.updateVariant(variantId, request, principal, httpRequest);
    }

    @PatchMapping("/variants/{variantId}/status")
    @PreAuthorize("hasAuthority('catalog:publish')")
    public VariantResponse changeVariantStatus(@PathVariable UUID variantId,
                                               @Valid @RequestBody VariantStatusChangeRequest request,
                                               @AuthenticationPrincipal AuthUserPrincipal principal,
                                               HttpServletRequest httpRequest) {
        return productService.changeVariantStatus(variantId, request, principal, httpRequest);
    }

    @DeleteMapping("/variants/{variantId}")
    @PreAuthorize("hasAuthority('catalog:delete')")
    public ResponseEntity<Void> deleteVariant(@PathVariable UUID variantId,
                                              @AuthenticationPrincipal AuthUserPrincipal principal,
                                              HttpServletRequest httpRequest) {
        productService.deleteVariant(variantId, principal, httpRequest);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/products/{productId}/images")
    @PreAuthorize("hasAuthority('catalog:write')")
    public ResponseEntity<ImageResponse> addImage(@PathVariable UUID productId,
                                                  @Valid @RequestBody ImageRequest request,
                                                  @AuthenticationPrincipal AuthUserPrincipal principal,
                                                  HttpServletRequest httpRequest) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(productService.addImage(productId, request, principal, httpRequest));
    }

    @DeleteMapping("/images/{imageId}")
    @PreAuthorize("hasAuthority('catalog:write')")
    public ResponseEntity<Void> deleteImage(@PathVariable UUID imageId,
                                            @AuthenticationPrincipal AuthUserPrincipal principal,
                                            HttpServletRequest httpRequest) {
        productService.deleteImage(imageId, principal, httpRequest);
        return ResponseEntity.noContent().build();
    }
}
