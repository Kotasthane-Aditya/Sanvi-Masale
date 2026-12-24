package com.sanvimasale.store.catalog.controller;

import com.sanvimasale.store.catalog.dto.CategoryTreeNode;
import com.sanvimasale.store.catalog.dto.ProductResponse;
import com.sanvimasale.store.catalog.service.CategoryService;
import com.sanvimasale.store.catalog.service.ProductService;
import com.sanvimasale.store.common.PageResponse;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

@Validated
@RestController
@RequestMapping("/api/v1/catalog")
public class PublicCatalogController {

    private final CategoryService categoryService;
    private final ProductService productService;

    public PublicCatalogController(CategoryService categoryService, ProductService productService) {
        this.categoryService = categoryService;
        this.productService = productService;
    }

    @GetMapping("/categories")
    public List<CategoryTreeNode> categories() {
        return categoryService.publicTree();
    }

    @GetMapping("/categories/{id}")
    public CategoryTreeNode category(@PathVariable UUID id) {
        return categoryService.getPublic(id);
    }

    @GetMapping("/products")
    public PageResponse<ProductResponse> products(
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) BigDecimal minPrice,
            @RequestParam(required = false) BigDecimal maxPrice,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue = "newest") String sort) {
        return productService.listPublic(categoryId, q, minPrice, maxPrice, page, size, sort);
    }

    @GetMapping("/products/{idOrSlug}")
    public ProductResponse product(@PathVariable String idOrSlug) {
        return productService.getPublic(idOrSlug);
    }
}
