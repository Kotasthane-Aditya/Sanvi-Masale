package com.sanvimasale.store.cart.service;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.cart.dto.AddCartItemRequest;
import com.sanvimasale.store.cart.dto.CartItemResponse;
import com.sanvimasale.store.cart.dto.CartResponse;
import com.sanvimasale.store.cart.dto.UpdateCartItemRequest;
import com.sanvimasale.store.cart.entity.Cart;
import com.sanvimasale.store.cart.entity.CartItem;
import com.sanvimasale.store.cart.entity.CartStatus;
import com.sanvimasale.store.cart.exception.CartException;
import com.sanvimasale.store.cart.repository.CartItemRepository;
import com.sanvimasale.store.cart.repository.CartRepository;
import com.sanvimasale.store.catalog.entity.CatalogStatus;
import com.sanvimasale.store.catalog.entity.Category;
import com.sanvimasale.store.catalog.entity.Product;
import com.sanvimasale.store.catalog.entity.ProductImage;
import com.sanvimasale.store.catalog.entity.ProductVariant;
import com.sanvimasale.store.catalog.repository.CategoryRepository;
import com.sanvimasale.store.catalog.repository.ProductImageRepository;
import com.sanvimasale.store.catalog.repository.ProductRepository;
import com.sanvimasale.store.catalog.repository.ProductVariantRepository;
import com.sanvimasale.store.inventory.InventoryRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class CartService {

    private static final int MAX_QUANTITY = 99;

    private final CartRepository cartRepository;
    private final CartItemRepository cartItemRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final ProductImageRepository imageRepository;
    private final CategoryRepository categoryRepository;
    private final InventoryRepository inventory;

    public CartService(CartRepository cartRepository, CartItemRepository cartItemRepository,
                       ProductVariantRepository variantRepository, ProductRepository productRepository,
                       ProductImageRepository imageRepository, CategoryRepository categoryRepository,
                       InventoryRepository inventory) {
        this.cartRepository = cartRepository;
        this.cartItemRepository = cartItemRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.imageRepository = imageRepository;
        this.categoryRepository = categoryRepository;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public CartResponse getMyCart(AuthUserPrincipal principal) {
        Cart cart = cartRepository.findByCustomerIdAndStatus(principal.id(), CartStatus.ACTIVE).orElse(null);
        if (cart == null) {
            return new CartResponse(null, CartStatus.ACTIVE.name(), "INR", List.of(), 0, BigDecimal.ZERO.setScale(2), null);
        }
        return toResponse(cart);
    }

    @Transactional
    public CartResponse addItem(AuthUserPrincipal principal, AddCartItemRequest request) {
        cartRepository.lockForCustomer(principal.id());
        Cart cart = getOrCreateActiveCart(principal.id());
        ProductVariant variant = activeVariant(request.variantId());
        Product product = activeProduct(variant.getProductId());
        activeCategory(product.getCategoryId());

        CartItem item = cartItemRepository.findByCartIdAndVariantId(cart.getId(), variant.getId()).orElse(null);
        int requestedQty = request.quantity();
        int newQty = item == null ? requestedQty : item.getQuantity() + requestedQty;
        if (newQty > MAX_QUANTITY) {
            throw new CartException(HttpStatus.BAD_REQUEST, "Bad Request", "Quantity cannot exceed " + MAX_QUANTITY + " per item.");
        }

        requireStock(variant.getId(), newQty);

        if (item == null) {
            item = new CartItem();
            item.setCart(cart);
            item.setVariantId(variant.getId());
            item.setQuantity(newQty);
            cart.getItems().add(item);
        } else {
            item.setQuantity(newQty);
        }
        // Server-side price snapshot/refresh from current active variant selling price.
        item.setUnitPriceSnapshot(scale(variant.getSellingPrice()));
        item.setCurrency("INR");
        cartItemRepository.save(item);
        cartRepository.saveAndFlush(cart);
        return toResponse(cartRepository.findByCustomerIdAndStatus(principal.id(), CartStatus.ACTIVE).orElse(cart));
    }

    @Transactional
    public CartResponse updateItem(AuthUserPrincipal principal, UUID itemId, UpdateCartItemRequest request) {
        Cart cart = requireActiveCart(principal.id());
        CartItem item = cartItemRepository.findById(itemId)
                .filter(i -> i.getCart().getId().equals(cart.getId()))
                .orElseThrow(() -> new CartException(HttpStatus.NOT_FOUND, "Not Found", "Cart item not found."));
        ProductVariant variant = activeVariant(item.getVariantId());
        Product product = activeProduct(variant.getProductId());
        activeCategory(product.getCategoryId());
        if (request.quantity() > item.getQuantity()) {
            requireStock(variant.getId(), request.quantity());
        }
        item.setQuantity(request.quantity());
        item.setUnitPriceSnapshot(scale(variant.getSellingPrice())); // refresh server-side
        cartItemRepository.save(item);
        cartRepository.saveAndFlush(cart);
        return toResponse(cartRepository.findByCustomerIdAndStatus(principal.id(), CartStatus.ACTIVE).orElse(cart));
    }

    @Transactional
    public CartResponse removeItem(AuthUserPrincipal principal, UUID itemId) {
        Cart cart = requireActiveCart(principal.id());
        CartItem item = cartItemRepository.findById(itemId)
                .filter(i -> i.getCart().getId().equals(cart.getId()))
                .orElseThrow(() -> new CartException(HttpStatus.NOT_FOUND, "Not Found", "Cart item not found."));
        cart.getItems().remove(item);
        cartItemRepository.delete(item);
        cartRepository.saveAndFlush(cart);
        return toResponse(cartRepository.findByCustomerIdAndStatus(principal.id(), CartStatus.ACTIVE).orElse(cart));
    }

    @Transactional
    public CartResponse clear(AuthUserPrincipal principal) {
        Cart cart = cartRepository.findByCustomerIdAndStatus(principal.id(), CartStatus.ACTIVE).orElse(null);
        if (cart == null) {
            return getMyCart(principal);
        }
        cart.getItems().clear();
        cartItemRepository.deleteAll(cartItemRepository.findByCartIdOrderByCreatedAtAsc(cart.getId()));
        cartRepository.saveAndFlush(cart);
        return getMyCart(principal);
    }

    private void requireStock(UUID variantId, int quantity) {
        int available = inventory.available(List.of(variantId)).getOrDefault(variantId, 0);
        if (available < quantity) {
            throw new CartException(HttpStatus.CONFLICT, "Out of Stock",
                    available == 0 ? "This item is out of stock." : "Only " + available + " left in stock.");
        }
    }

    private Cart getOrCreateActiveCart(UUID customerId) {
        return cartRepository.findByCustomerIdAndStatus(customerId, CartStatus.ACTIVE)
                .orElseGet(() -> {
                    Cart cart = new Cart();
                    cart.setCustomerId(customerId);
                    cart.setStatus(CartStatus.ACTIVE);
                    cart.setCurrency("INR");
                    return cartRepository.saveAndFlush(cart);
                });
    }

    private Cart requireActiveCart(UUID customerId) {
        return cartRepository.findByCustomerIdAndStatus(customerId, CartStatus.ACTIVE)
                .orElseThrow(() -> new CartException(HttpStatus.NOT_FOUND, "Not Found", "Active cart not found."));
    }

    private ProductVariant activeVariant(UUID variantId) {
        ProductVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> new CartException(HttpStatus.NOT_FOUND, "Not Found", "Variant not found."));
        if (variant.getDeletedAt() != null || variant.getStatus() != CatalogStatus.ACTIVE) {
            throw new CartException(HttpStatus.BAD_REQUEST, "Bad Request", "Variant is not available.");
        }
        if (!"INR".equals(variant.getCurrency())) {
            throw new CartException(HttpStatus.BAD_REQUEST, "Bad Request", "Only INR variants are supported.");
        }
        return variant;
    }

    private Product activeProduct(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new CartException(HttpStatus.NOT_FOUND, "Not Found", "Product not found."));
        if (product.getDeletedAt() != null || product.getStatus() != CatalogStatus.ACTIVE) {
            throw new CartException(HttpStatus.BAD_REQUEST, "Bad Request", "Product is not available.");
        }
        return product;
    }

    private Category activeCategory(UUID categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new CartException(HttpStatus.BAD_REQUEST, "Bad Request", "Category not found."));
        if (category.getDeletedAt() != null || category.getStatus() != com.sanvimasale.store.catalog.entity.CategoryStatus.ACTIVE) {
            throw new CartException(HttpStatus.BAD_REQUEST, "Bad Request", "Category is not available.");
        }
        return category;
    }

    private CartResponse toResponse(Cart cart) {
        List<CartItem> items = cartItemRepository.findByCartIdOrderByCreatedAtAsc(cart.getId());
        if (items.isEmpty()) {
            return new CartResponse(cart.getId(), cart.getStatus().name(), cart.getCurrency(), List.of(), 0,
                    BigDecimal.ZERO.setScale(2), cart.getUpdatedAt());
        }
        List<UUID> variantIds = items.stream().map(CartItem::getVariantId).toList();
        Map<UUID, ProductVariant> variants = variantRepository.findAllById(variantIds).stream()
                .collect(Collectors.toMap(ProductVariant::getId, Function.identity()));
        List<UUID> productIds = variants.values().stream().map(ProductVariant::getProductId).distinct().toList();
        Map<UUID, Product> products = productRepository.findAllById(productIds).stream()
                .collect(Collectors.toMap(Product::getId, Function.identity()));
        Map<UUID, String> images = imageRepository.findByProductIdInOrderBySortOrderAsc(productIds)
                .stream()
                .collect(Collectors.groupingBy(ProductImage::getProductId,
                        Collectors.collectingAndThen(Collectors.toList(),
                                list -> list.stream().min(Comparator.comparing(ProductImage::getSortOrder)
                                        .thenComparing(ProductImage::getCreatedAt)).map(ProductImage::getUrl).orElse(null))));

        Map<UUID, Integer> stock = inventory.available(variantIds);
        List<CartItemResponse> responses = items.stream().map(item -> {
            ProductVariant variant = variants.get(item.getVariantId());
            Product product = variant == null ? null : products.get(variant.getProductId());
            boolean available = variant != null && product != null
                    && variant.getDeletedAt() == null && variant.getStatus() == CatalogStatus.ACTIVE
                    && product.getDeletedAt() == null && product.getStatus() == CatalogStatus.ACTIVE
                    && stock.getOrDefault(item.getVariantId(), 0) >= item.getQuantity();
            // Checkout charges today's price, so the cart must show today's price too.
            BigDecimal unit = scale(variant != null ? variant.getSellingPrice() : item.getUnitPriceSnapshot());
            BigDecimal line = unit.multiply(BigDecimal.valueOf(item.getQuantity())).setScale(2, RoundingMode.HALF_UP);
            return new CartItemResponse(
                    item.getId(),
                    product == null ? null : product.getId(),
                    product == null ? "Unavailable product" : product.getName(),
                    product == null ? null : product.getSlug(),
                    item.getVariantId(),
                    variant == null ? "N/A" : variant.getSku(),
                    variant == null ? "Unavailable variant" : variant.getTitle(),
                    item.getQuantity(),
                    unit,
                    line,
                    item.getCurrency(),
                    product == null ? null : images.get(product.getId()),
                    available
            );
        }).toList();

        BigDecimal subtotal = responses.stream().map(CartItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add).setScale(2, RoundingMode.HALF_UP);
        int count = responses.stream().mapToInt(CartItemResponse::quantity).sum();
        return new CartResponse(cart.getId(), cart.getStatus().name(), cart.getCurrency(), responses, count, subtotal, cart.getUpdatedAt());
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
