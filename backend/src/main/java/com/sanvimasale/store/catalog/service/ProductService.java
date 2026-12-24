package com.sanvimasale.store.catalog.service;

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
import com.sanvimasale.store.catalog.entity.Category;
import com.sanvimasale.store.catalog.entity.Product;
import com.sanvimasale.store.catalog.entity.ProductImage;
import com.sanvimasale.store.catalog.entity.ProductVariant;
import com.sanvimasale.store.catalog.exception.CatalogException;
import com.sanvimasale.store.catalog.repository.CategoryRepository;
import com.sanvimasale.store.catalog.repository.ProductImageRepository;
import com.sanvimasale.store.catalog.repository.ProductRepository;
import com.sanvimasale.store.catalog.repository.ProductVariantRepository;
import com.sanvimasale.store.common.PageResponse;
import com.sanvimasale.store.inventory.InventoryRepository;
import com.sanvimasale.store.pricing.dto.PriceBreakdown;
import com.sanvimasale.store.pricing.service.GstCalculator;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ProductService {

    private final ProductRepository productRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductImageRepository imageRepository;
    private final CategoryRepository categoryRepository;
    private final GstCalculator gstCalculator;
    private final CatalogValidator validator;
    private final CatalogAuditService audit;
    private final InventoryRepository inventory;

    public ProductService(ProductRepository productRepository, ProductVariantRepository variantRepository,
                          ProductImageRepository imageRepository, CategoryRepository categoryRepository,
                          GstCalculator gstCalculator, CatalogValidator validator, CatalogAuditService audit,
                          InventoryRepository inventory) {
        this.productRepository = productRepository;
        this.variantRepository = variantRepository;
        this.imageRepository = imageRepository;
        this.categoryRepository = categoryRepository;
        this.gstCalculator = gstCalculator;
        this.validator = validator;
        this.audit = audit;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listPublic(UUID categoryId, String q, BigDecimal minPrice,
                                                    BigDecimal maxPrice, int page, int size, String sort) {
        List<UUID> activeCategoryIds = categoryRepository.findAllByOrderBySortOrderAscNameAsc().stream()
                .filter(c -> c.getDeletedAt() == null && c.getStatus() == com.sanvimasale.store.catalog.entity.CategoryStatus.ACTIVE)
                .map(Category::getId)
                .toList();
        if (activeCategoryIds.isEmpty()) {
            return PageResponse.of(List.of(), page, size, 0);
        }
        if (minPrice != null && maxPrice != null && minPrice.compareTo(maxPrice) > 0) {
            throw validator.badRequest("minPrice", "minPrice cannot exceed maxPrice.");
        }
        Sort sorting = switch (sort == null ? "newest" : sort) {
            case "newest" -> Sort.by(Sort.Order.desc("createdAt"), Sort.Order.asc("name"));
            case "oldest" -> Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("name"));
            case "name_asc" -> Sort.by(Sort.Order.asc("name"));
            default -> throw validator.badRequest("sort", "Supported sort values: newest, oldest, name_asc.");
        };
        Specification<Product> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            predicates.add(cb.equal(root.get("status"), CatalogStatus.ACTIVE));
            predicates.add(root.get("categoryId").in(activeCategoryIds));
            jakarta.persistence.criteria.Subquery<UUID> activeVariantExists = query.subquery(UUID.class);
            jakarta.persistence.criteria.Root<ProductVariant> activeVariant = activeVariantExists.from(ProductVariant.class);
            activeVariantExists.select(activeVariant.get("id")).where(
                    cb.equal(activeVariant.get("productId"), root.get("id")),
                    cb.equal(activeVariant.get("status"), CatalogStatus.ACTIVE),
                    cb.isNull(activeVariant.get("deletedAt")));
            predicates.add(cb.exists(activeVariantExists));
            if (categoryId != null) {
                predicates.add(cb.equal(root.get("categoryId"), categoryId));
            }
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("brand")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern),
                        cb.like(cb.lower(cb.function("jsonb_extract_path_text", String.class,
                                root.get("specifications"), cb.literal("marathiName"))), pattern)));
            }
            if (minPrice != null || maxPrice != null) {
                jakarta.persistence.criteria.Subquery<UUID> sub = query.subquery(UUID.class);
                jakarta.persistence.criteria.Root<ProductVariant> variant = sub.from(ProductVariant.class);
                List<jakarta.persistence.criteria.Predicate> vp = new ArrayList<>();
                vp.add(cb.equal(variant.get("productId"), root.get("id")));
                vp.add(cb.equal(variant.get("status"), CatalogStatus.ACTIVE));
                vp.add(cb.isNull(variant.get("deletedAt")));
                if (minPrice != null) vp.add(cb.greaterThanOrEqualTo(variant.get("sellingPrice"), minPrice));
                if (maxPrice != null) vp.add(cb.lessThanOrEqualTo(variant.get("sellingPrice"), maxPrice));
                sub.select(variant.get("id")).where(vp.toArray(new jakarta.persistence.criteria.Predicate[0]));
                predicates.add(cb.exists(sub));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        Page<Product> result = productRepository.findAll(spec, PageRequest.of(page, size, sorting));
        return assemblePage(result, true);
    }

    @Transactional(readOnly = true)
    public ProductResponse getPublic(String idOrSlug) {
        Product product = findProductByIdOrSlug(idOrSlug);
        if (product.getStatus() != CatalogStatus.ACTIVE) {
            validator.notFound("Product", product.getId());
        }
        Category category = activeCategory(product.getCategoryId());
        if (category.getStatus() != com.sanvimasale.store.catalog.entity.CategoryStatus.ACTIVE) {
            validator.notFound("Product", product.getId());
        }
        List<ProductVariant> activeVariants = variantRepository.findByProductIdAndDeletedAtIsNullOrderBySkuAsc(product.getId()).stream()
                .filter(v -> v.getStatus() == CatalogStatus.ACTIVE).toList();
        if (activeVariants.isEmpty()) {
            validator.notFound("Product", product.getId());
        }
        return toResponse(product, activeVariants,
                imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(product.getId()),
                category.getName(), stockFor(activeVariants));
    }

    @Transactional(readOnly = true)
    public PageResponse<ProductResponse> listAdmin(CatalogStatus status, UUID categoryId, String q, int page, int size) {
        Specification<Product> spec = (root, query, cb) -> {
            List<jakarta.persistence.criteria.Predicate> predicates = new ArrayList<>();
            predicates.add(cb.isNull(root.get("deletedAt")));
            if (status != null) predicates.add(cb.equal(root.get("status"), status));
            if (categoryId != null) predicates.add(cb.equal(root.get("categoryId"), categoryId));
            if (q != null && !q.isBlank()) {
                String pattern = "%" + q.trim().toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("name")), pattern),
                        cb.like(cb.lower(root.get("slug")), pattern),
                        cb.like(cb.lower(root.get("brand")), pattern)));
            }
            return cb.and(predicates.toArray(new jakarta.persistence.criteria.Predicate[0]));
        };
        Page<Product> result = productRepository.findAll(spec,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("updatedAt"), Sort.Order.asc("name"))));
        return assemblePage(result, false);
    }

    @Transactional(readOnly = true)
    public ProductResponse getAdmin(UUID id) {
        return toFullResponse(activeProduct(id), false);
    }

    @Transactional
    public ProductResponse create(ProductRequest request, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        activeCategory(request.categoryId());
        String slug = validator.slug(request.slug(), request.name(), 220);
        if (productRepository.existsBySlugAndDeletedAtIsNull(slug)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict", "Product slug already exists: " + slug);
        }
        validator.hsn(request.gstRate(), request.hsnCode());
        if (request.status() == CatalogStatus.ACTIVE) {
            throw validator.badRequest("status", "Create product as DRAFT, add an ACTIVE variant, then activate the product.");
        }
        Product product = new Product();
        product.setCategoryId(request.categoryId());
        product.setName(request.name().trim());
        product.setSlug(slug);
        product.setDescription(request.description());
        product.setBrand(request.brand());
        product.setStatus(request.status());
        product.setGstRate(request.gstRate());
        product.setHsnCode(request.hsnCode());
        product.setGstInclusive(request.gstInclusive() == null || request.gstInclusive());
        product.setSpecifications(validator.sanitizeSpecifications(request.specifications()));
        product.setCreatedBy(principal == null ? null : principal.id());
        product.setUpdatedBy(principal == null ? null : principal.id());
        product = productRepository.saveAndFlush(product);
        audit.audit(principal, "CATALOG_PRODUCT_CREATED", "PRODUCT", product.getId().toString(),
                Map.of("slug", slug, "status", product.getStatus().name()), httpRequest);
        return toFullResponse(product, false);
    }

    @Transactional
    public ProductResponse update(UUID id, ProductUpdateRequest request, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Product product = activeProduct(id);
        validator.version(request.version(), product.getVersion());
        activeCategory(request.categoryId());
        String slug = validator.slug(request.slug(), request.name(), 220);
        if (productRepository.existsBySlugAndDeletedAtIsNullAndIdNot(slug, id)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict", "Product slug already exists: " + slug);
        }
        validator.hsn(request.gstRate(), request.hsnCode());
        if (request.status() == CatalogStatus.ACTIVE
                && !variantRepository.existsByProductIdAndStatusAndDeletedAtIsNull(id, CatalogStatus.ACTIVE)) {
            throw validator.badRequest("status", "Activate at least one variant before activating the product.");
        }
        product.setCategoryId(request.categoryId());
        product.setName(request.name().trim());
        product.setSlug(slug);
        product.setDescription(request.description());
        product.setBrand(request.brand());
        product.setStatus(request.status());
        product.setGstRate(request.gstRate());
        product.setHsnCode(request.hsnCode());
        product.setGstInclusive(request.gstInclusive() == null || request.gstInclusive());
        product.setSpecifications(validator.sanitizeSpecifications(request.specifications()));
        product.setUpdatedBy(principal == null ? null : principal.id());
        product = productRepository.saveAndFlush(product);
        audit.audit(principal, "CATALOG_PRODUCT_UPDATED", "PRODUCT", id.toString(),
                Map.of("slug", slug, "status", product.getStatus().name(), "version", product.getVersion()), httpRequest);
        return toFullResponse(product, false);
    }

    @Transactional
    public ProductResponse changeStatus(UUID id, ProductStatusChangeRequest request,
                                        AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Product product = activeProduct(id);
        validator.version(request.version(), product.getVersion());
        if (request.status() == CatalogStatus.ACTIVE
                && !variantRepository.existsByProductIdAndStatusAndDeletedAtIsNull(id, CatalogStatus.ACTIVE)) {
            throw validator.badRequest("status", "Activate at least one variant before activating the product.");
        }
        product.setStatus(request.status());
        product.setUpdatedBy(principal == null ? null : principal.id());
        product = productRepository.saveAndFlush(product);
        audit.audit(principal, "CATALOG_PRODUCT_STATUS_CHANGED", "PRODUCT", id.toString(),
                Map.of("status", product.getStatus().name(), "version", product.getVersion()), httpRequest);
        return toFullResponse(product, false);
    }

    @Transactional
    public void delete(UUID id, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Product product = activeProduct(id);
        Instant now = Instant.now();
        product.setDeletedAt(now);
        product.setStatus(CatalogStatus.ARCHIVED);
        productRepository.saveAndFlush(product);
        for (ProductVariant variant : variantRepository.findByProductIdAndDeletedAtIsNullOrderBySkuAsc(id)) {
            variant.setDeletedAt(now);
            variant.setStatus(CatalogStatus.ARCHIVED);
            variantRepository.save(variant);
        }
        for (ProductImage image : imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(id)) {
            imageRepository.delete(image);
        }
        audit.audit(principal, "CATALOG_PRODUCT_DELETED", "PRODUCT", id.toString(),
                Map.of("slug", product.getSlug()), httpRequest);
    }

    @Transactional
    public VariantResponse addVariant(UUID productId, VariantRequest request,
                                      AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        activeProduct(productId);
        validator.sku(request.sku());
        validator.prices(request.mrp(), request.sellingPrice(), request.currency());
        if (variantRepository.existsBySkuAndDeletedAtIsNull(request.sku())) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict", "SKU already exists: " + request.sku());
        }
        ProductVariant variant = new ProductVariant();
        variant.setProductId(productId);
        variant.setSku(request.sku());
        variant.setTitle(request.title().trim());
        variant.setAttributes(validator.sanitizeAttributes(request.attributes()));
        variant.setMrp(request.mrp());
        variant.setSellingPrice(request.sellingPrice());
        variant.setCurrency("INR");
        variant.setStatus(request.status() == null ? CatalogStatus.DRAFT : request.status());
        variant = variantRepository.saveAndFlush(variant);
        audit.audit(principal, "CATALOG_VARIANT_CREATED", "VARIANT", variant.getId().toString(),
                Map.of("sku", variant.getSku(), "status", variant.getStatus().name()), httpRequest);
        return toVariantResponse(variant, productId);
    }

    @Transactional
    public VariantResponse updateVariant(UUID variantId, VariantUpdateRequest request,
                                         AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        ProductVariant variant = activeVariant(variantId);
        validator.version(request.version(), variant.getVersion());
        validator.sku(request.sku());
        validator.prices(request.mrp(), request.sellingPrice(), request.currency());
        if (variantRepository.existsBySkuAndDeletedAtIsNullAndIdNot(request.sku(), variantId)) {
            throw new CatalogException(HttpStatus.CONFLICT, "Conflict", "SKU already exists: " + request.sku());
        }
        variant.setSku(request.sku());
        variant.setTitle(request.title().trim());
        variant.setAttributes(validator.sanitizeAttributes(request.attributes()));
        variant.setMrp(request.mrp());
        variant.setSellingPrice(request.sellingPrice());
        variant.setCurrency("INR");
        if (request.status() != null) variant.setStatus(request.status());
        variant = variantRepository.saveAndFlush(variant);
        audit.audit(principal, "CATALOG_VARIANT_UPDATED", "VARIANT", variantId.toString(),
                Map.of("sku", variant.getSku(), "status", variant.getStatus().name(), "version", variant.getVersion()), httpRequest);
        return toVariantResponse(variant, variant.getProductId());
    }

    @Transactional
    public VariantResponse changeVariantStatus(UUID variantId, VariantStatusChangeRequest request,
                                               AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        ProductVariant variant = activeVariant(variantId);
        validator.version(request.version(), variant.getVersion());
        variant.setStatus(request.status());
        variant = variantRepository.saveAndFlush(variant);
        audit.audit(principal, "CATALOG_VARIANT_STATUS_CHANGED", "VARIANT", variantId.toString(),
                Map.of("sku", variant.getSku(), "status", variant.getStatus().name(), "version", variant.getVersion()), httpRequest);
        return toVariantResponse(variant, variant.getProductId());
    }

    @Transactional
    public void deleteVariant(UUID variantId, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        ProductVariant variant = activeVariant(variantId);
        variant.setDeletedAt(Instant.now());
        variant.setStatus(CatalogStatus.ARCHIVED);
        variantRepository.saveAndFlush(variant);
        imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(variant.getProductId()).stream()
                .filter(img -> variantId.equals(img.getVariantId()))
                .forEach(imageRepository::delete);
        audit.audit(principal, "CATALOG_VARIANT_DELETED", "VARIANT", variantId.toString(),
                Map.of("sku", variant.getSku()), httpRequest);
    }

    @Transactional
    public ImageResponse addImage(UUID productId, ImageRequest request,
                                  AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        Product product = activeProduct(productId);
        validator.imageUrl(request.url());
        if (request.variantId() != null) {
            ProductVariant variant = variantRepository.findById(request.variantId())
                    .filter(v -> v.getDeletedAt() == null && productId.equals(v.getProductId()))
                    .orElseThrow(() -> validator.badRequest("variantId", "Variant does not belong to this product."));
        }
        ProductImage image = new ProductImage();
        image.setProductId(product.getId());
        image.setVariantId(request.variantId());
        image.setUrl(request.url());
        image.setAltText(request.altText());
        image.setSortOrder(request.sortOrder());
        image = imageRepository.saveAndFlush(image);
        audit.audit(principal, "CATALOG_IMAGE_ADDED", "IMAGE", image.getId().toString(),
                Map.of("productId", productId.toString(), "sortOrder", image.getSortOrder()), httpRequest);
        return toImageResponse(image);
    }

    @Transactional
    public void deleteImage(UUID imageId, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        ProductImage image = imageRepository.findById(imageId).orElseThrow(() -> {
            validator.notFound("Image", imageId);
            return new IllegalStateException();
        });
        imageRepository.delete(image);
        audit.audit(principal, "CATALOG_IMAGE_DELETED", "IMAGE", imageId.toString(),
                Map.of("productId", image.getProductId().toString()), httpRequest);
    }

    private PageResponse<ProductResponse> assemblePage(Page<Product> page, boolean publicView) {
        List<Product> products = page.getContent();
        List<UUID> ids = products.stream().map(Product::getId).toList();
        Map<UUID, List<ProductVariant>> variantsById = new HashMap<>();
        if (!ids.isEmpty()) {
            for (ProductVariant variant : variantRepository.findByProductIdInAndDeletedAtIsNull(ids)) {
                variantsById.computeIfAbsent(variant.getProductId(), k -> new ArrayList<>()).add(variant);
            }
        }
        Map<UUID, List<ProductImage>> imagesById = new HashMap<>();
        if (!ids.isEmpty()) {
            for (ProductImage image : imageRepository.findByProductIdInOrderBySortOrderAsc(ids)) {
                imagesById.computeIfAbsent(image.getProductId(), k -> new ArrayList<>()).add(image);
            }
        }
        Map<UUID, Integer> stock = inventory.available(variantsById.values().stream()
                .flatMap(List::stream).map(ProductVariant::getId).toList());
        Map<UUID, String> categoryNames = new HashMap<>();
        for (Product product : products) {
            categoryNames.computeIfAbsent(product.getCategoryId(), this::categoryName);
        }
        List<ProductResponse> responses = products.stream()
                .map(p -> toResponse(p,
                        variantsById.getOrDefault(p.getId(), List.of()).stream()
                                .filter(v -> !publicView || v.getStatus() == CatalogStatus.ACTIVE).toList(),
                        imagesById.getOrDefault(p.getId(), List.of()),
                        categoryNames.get(p.getCategoryId()), stock))
                .toList();
        return PageResponse.of(responses, page.getNumber(), page.getSize(), page.getTotalElements());
    }

    private ProductResponse toFullResponse(Product product, boolean publicView) {
        List<ProductVariant> variants = variantRepository.findByProductIdAndDeletedAtIsNullOrderBySkuAsc(product.getId())
                .stream().filter(v -> !publicView || v.getStatus() == CatalogStatus.ACTIVE).toList();
        List<ProductImage> images = imageRepository.findByProductIdOrderBySortOrderAscCreatedAtAsc(product.getId());
        return toResponse(product, variants, images, categoryName(product.getCategoryId()), stockFor(variants));
    }

    private ProductResponse toResponse(Product product, List<ProductVariant> variants,
                                       List<ProductImage> images, String categoryName, Map<UUID, Integer> stock) {
        List<VariantResponse> variantResponses = variants.stream()
                .sorted(Comparator.comparing(ProductVariant::getSku))
                .map(v -> toVariantResponse(v, product.getId(), product, stock.getOrDefault(v.getId(), 0) > 0))
                .toList();
        BigDecimal startingPrice = variantResponses.stream()
                .map(v -> v.price().sellingPrice())
                .min(Comparator.naturalOrder())
                .orElse(null);
        return new ProductResponse(product.getId(), product.getCategoryId(), categoryName,
                product.getName(), product.getSlug(), product.getDescription(), product.getBrand(),
                product.getStatus(), product.getGstRate(), product.getHsnCode(), product.isGstInclusive(),
                product.getSpecifications(), variantResponses,
                images.stream().map(this::toImageResponse).toList(),
                startingPrice, product.getVersion(), product.getCreatedAt(), product.getUpdatedAt());
    }

    private VariantResponse toVariantResponse(ProductVariant variant, UUID productId) {
        Product product = activeProduct(productId);
        return toVariantResponse(variant, productId, product, stockFor(List.of(variant)).getOrDefault(variant.getId(), 0) > 0);
    }

    private Map<UUID, Integer> stockFor(List<ProductVariant> variants) {
        return inventory.available(variants.stream().map(ProductVariant::getId).toList());
    }

    private VariantResponse toVariantResponse(ProductVariant variant, UUID productId, Product product, boolean inStock) {
        PriceBreakdown price = gstCalculator.calculate(variant.getMrp(), variant.getSellingPrice(),
                variant.getCurrency(), product.getGstRate(), product.getHsnCode(), product.isGstInclusive());
        return new VariantResponse(variant.getId(), productId, variant.getSku(), variant.getTitle(),
                variant.getAttributes(), price, variant.getStatus(), variant.getVersion(),
                variant.getCreatedAt(), variant.getUpdatedAt(), inStock);
    }

    private ImageResponse toImageResponse(ProductImage image) {
        return new ImageResponse(image.getId(), image.getProductId(), image.getVariantId(),
                image.getUrl(), image.getAltText(), image.getSortOrder());
    }

    private Product activeProduct(UUID id) {
        return productRepository.findById(id).filter(p -> p.getDeletedAt() == null).orElseThrow(() -> {
            validator.notFound("Product", id);
            return new IllegalStateException();
        });
    }

    private Product findProductByIdOrSlug(String idOrSlug) {
        try {
            return activeProduct(UUID.fromString(idOrSlug));
        } catch (IllegalArgumentException ignored) {
            return productRepository.findBySlugAndDeletedAtIsNull(idOrSlug)
                    .orElseThrow(() -> new CatalogException(HttpStatus.NOT_FOUND, "Not Found", "Product not found: " + idOrSlug));
        }
    }

    private Category activeCategory(UUID id) {
        return categoryRepository.findById(id).filter(c -> c.getDeletedAt() == null).orElseThrow(() -> {
            validator.notFound("Category", id);
            return new IllegalStateException();
        });
    }

    private String categoryName(UUID id) {
        return categoryRepository.findById(id).map(Category::getName).orElse(null);
    }

    private ProductVariant activeVariant(UUID id) {
        return variantRepository.findById(id).filter(v -> v.getDeletedAt() == null).orElseThrow(() -> {
            validator.notFound("Variant", id);
            return new IllegalStateException();
        });
    }
}
