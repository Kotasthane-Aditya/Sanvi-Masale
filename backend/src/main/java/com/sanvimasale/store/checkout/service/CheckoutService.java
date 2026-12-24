package com.sanvimasale.store.checkout.service;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.auth.service.AuthAuditService;
import com.sanvimasale.store.cart.entity.Cart;
import com.sanvimasale.store.cart.entity.CartItem;
import com.sanvimasale.store.cart.entity.CartStatus;
import com.sanvimasale.store.cart.repository.CartRepository;
import com.sanvimasale.store.catalog.entity.CatalogStatus;
import com.sanvimasale.store.catalog.entity.Category;
import com.sanvimasale.store.catalog.entity.Product;
import com.sanvimasale.store.catalog.entity.ProductVariant;
import com.sanvimasale.store.catalog.repository.CategoryRepository;
import com.sanvimasale.store.catalog.repository.ProductRepository;
import com.sanvimasale.store.catalog.repository.ProductVariantRepository;
import com.sanvimasale.store.checkout.dto.AddressRequest;
import com.sanvimasale.store.checkout.dto.AddressResponse;
import com.sanvimasale.store.checkout.dto.CheckoutOptionsResponse;
import com.sanvimasale.store.checkout.dto.CheckoutRequest;
import com.sanvimasale.store.checkout.dto.OrderItemResponse;
import com.sanvimasale.store.checkout.dto.OrderResponse;
import com.sanvimasale.store.checkout.dto.OrderStatusHistoryResponse;
import com.sanvimasale.store.checkout.entity.CustomerAddress;
import com.sanvimasale.store.checkout.entity.Order;
import com.sanvimasale.store.checkout.entity.OrderItem;
import com.sanvimasale.store.checkout.entity.OrderStatusHistory;
import com.sanvimasale.store.checkout.exception.CheckoutException;
import com.sanvimasale.store.checkout.repository.CustomerAddressRepository;
import com.sanvimasale.store.checkout.repository.OrderItemRepository;
import com.sanvimasale.store.checkout.repository.OrderRepository;
import com.sanvimasale.store.checkout.repository.OrderStatusHistoryRepository;
import com.sanvimasale.store.config.CheckoutProperties;
import com.sanvimasale.store.inventory.InventoryRepository;
import com.sanvimasale.store.pricing.dto.PriceBreakdown;
import com.sanvimasale.store.pricing.service.GstCalculator;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CheckoutService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyyMMdd");
    private static final String SHIPPING_STANDARD = "STANDARD";
    private static final String PAYMENT_COD = "COD";
    private static final BigDecimal ZERO = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

    private final CustomerAddressRepository addressRepository;
    private final CartRepository cartRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final ProductVariantRepository variantRepository;
    private final ProductRepository productRepository;
    private final CategoryRepository categoryRepository;
    private final GstCalculator gstCalculator;
    private final CheckoutProperties properties;
    private final AuthAuditService audit;
    private final InventoryRepository inventory;

    public CheckoutService(CustomerAddressRepository addressRepository, CartRepository cartRepository,
                           OrderRepository orderRepository, OrderItemRepository orderItemRepository,
                           OrderStatusHistoryRepository historyRepository,
                           ProductVariantRepository variantRepository, ProductRepository productRepository,
                           CategoryRepository categoryRepository, GstCalculator gstCalculator,
                           CheckoutProperties properties, AuthAuditService audit,
                           InventoryRepository inventory) {
        this.addressRepository = addressRepository;
        this.cartRepository = cartRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.variantRepository = variantRepository;
        this.productRepository = productRepository;
        this.categoryRepository = categoryRepository;
        this.gstCalculator = gstCalculator;
        this.properties = properties;
        this.audit = audit;
        this.inventory = inventory;
    }

    @Transactional(readOnly = true)
    public CheckoutOptionsResponse options() {
        return new CheckoutOptionsResponse("INR", List.of(SHIPPING_STANDARD),
                scale(properties.flatShippingFee()), scale(properties.freeShippingThreshold()),
                enabledPaymentMethods());
    }

    @Transactional
    public AddressResponse createAddress(AuthUserPrincipal principal, AddressRequest request) {
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault())
                || addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(principal.id()).isEmpty();
        if (makeDefault) {
            addressRepository.findByUserIdAndIsDefaultTrue(principal.id()).ifPresent(existing -> {
                existing.setDefault(false);
                addressRepository.saveAndFlush(existing);
            });
        }
        CustomerAddress address = new CustomerAddress();
        apply(address, principal.id(), request);
        address.setDefault(makeDefault);
        address = addressRepository.saveAndFlush(address);
        return toResponse(address);
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> listAddresses(AuthUserPrincipal principal) {
        return addressRepository.findByUserIdOrderByIsDefaultDescCreatedAtDesc(principal.id()).stream()
                .map(this::toResponse).toList();
    }

    @Transactional
    public void deleteAddress(AuthUserPrincipal principal, UUID addressId) {
        CustomerAddress address = addressRepository.findById(addressId)
                .filter(a -> a.getUserId().equals(principal.id()))
                .orElseThrow(() -> new CheckoutException(HttpStatus.NOT_FOUND, "Not Found", "Address not found."));
        addressRepository.delete(address);
        addressRepository.flush();
    }

    @Transactional
    public OrderResponse checkout(AuthUserPrincipal principal, CheckoutRequest request,
                                  String idempotencyKey, HttpServletRequest httpRequest) {
        if (idempotencyKey == null || !idempotencyKey.matches("[A-Za-z0-9._:-]{8,100}")) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request",
                    "A valid Idempotency-Key header (8-100 characters) is required.");
        }
        Order existing = orderRepository.findByIdempotencyKey(idempotencyKey).orElse(null);
        if (existing != null) {
            if (!existing.getCustomerId().equals(principal.id())) {
                throw new CheckoutException(HttpStatus.CONFLICT, "Conflict", "Idempotency key already used.");
            }
            return toResponse(existing);
        }

        Cart cart = cartRepository.findByCustomerIdAndStatus(principal.id(), CartStatus.ACTIVE)
                .orElseThrow(() -> new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Cart is empty."));
        if (cart.getItems().isEmpty()) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Cart is empty.");
        }
        if (!SHIPPING_STANDARD.equals(request.shippingMethod())) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Supported shipping method: STANDARD.");
        }
        if (!enabledPaymentMethods().contains(request.paymentMethod())) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Selected payment method is not enabled.");
        }
        CustomerAddress address = addressRepository.findById(request.addressId())
                .filter(a -> a.getUserId().equals(principal.id()))
                .orElseThrow(() -> new CheckoutException(HttpStatus.NOT_FOUND, "Not Found", "Address not found."));

        // Recompute every line from authoritative active catalog data; never trust client or stale cart snapshot.
        List<OrderItem> lines = new ArrayList<>();
        BigDecimal mrps = ZERO;
        BigDecimal discounts = ZERO;
        BigDecimal taxes = ZERO;
        for (CartItem item : cart.getItems()) {
            ProductVariant variant = activeVariant(item.getVariantId());
            Product product = activeProduct(variant.getProductId());
            activeCategory(product.getCategoryId());
            PriceBreakdown price = gstCalculator.calculate(variant.getMrp(), variant.getSellingPrice(),
                    "INR", product.getGstRate(), product.getHsnCode(), product.isGstInclusive());
            BigDecimal qty = BigDecimal.valueOf(item.getQuantity());
            BigDecimal lineMrp = price.mrp().multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineSelling = price.sellingPrice().multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineDiscount = price.discountAmount().multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTaxable = price.taxableValue().multiply(qty).setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineTax = price.gstAmount().multiply(qty).setScale(2, RoundingMode.HALF_UP);

            OrderItem orderItem = new OrderItem();
            orderItem.setProductId(product.getId());
            orderItem.setVariantId(variant.getId());
            orderItem.setSkuSnapshot(variant.getSku());
            orderItem.setNameSnapshot(product.getName());
            orderItem.setVariantTitleSnapshot(variant.getTitle());
            orderItem.setQuantity(item.getQuantity());
            orderItem.setUnitPrice(price.sellingPrice());
            orderItem.setMrpSnapshot(price.mrp());
            orderItem.setTaxableValue(lineTaxable);
            orderItem.setTaxAmount(lineTax);
            orderItem.setDiscountAmount(lineDiscount);
            orderItem.setLineTotal(lineSelling);
            orderItem.setGstRate(price.gstRate());
            orderItem.setHsnCode(price.hsnCode());
            orderItem.setCurrency("INR");
            lines.add(orderItem);

            mrps = mrps.add(lineMrp);
            discounts = discounts.add(lineDiscount);
            taxes = taxes.add(lineTax);
        }
        BigDecimal merchandiseTotal = mrps.subtract(discounts).setScale(2, RoundingMode.HALF_UP);
        BigDecimal shipping = merchandiseTotal.compareTo(scale(properties.freeShippingThreshold())) >= 0
                ? ZERO : scale(properties.flatShippingFee());
        BigDecimal grandTotal = merchandiseTotal.add(shipping).setScale(2, RoundingMode.HALF_UP);

        if (request.expectedTotal() != null && request.expectedTotal().compareTo(grandTotal) != 0) {
            throw new CheckoutException(HttpStatus.CONFLICT, "Price Changed",
                    "Prices have changed. Please check the new total and place your order again.");
        }

        // Reserve stock in a fixed order so two concurrent checkouts cannot deadlock.
        lines.sort(Comparator.comparing(OrderItem::getVariantId));
        for (OrderItem line : lines) {
            if (!inventory.reserve(line.getVariantId(), line.getQuantity())) {
                throw new CheckoutException(HttpStatus.CONFLICT, "Out of Stock",
                        "Not enough stock for " + line.getNameSnapshot() + " (" + line.getVariantTitleSnapshot()
                                + "). Reduce the quantity or remove it from your cart.");
            }
        }

        Order order = new Order();
        order.setOrderNumber(generateOrderNumber());
        order.setCustomerId(principal.id());
        order.setStatus("PLACED");
        order.setCurrency("INR");
        order.setSubtotal(mrps);
        order.setDiscountTotal(discounts);
        order.setTaxTotal(taxes);
        order.setShippingTotal(shipping);
        order.setGrandTotal(grandTotal);
        order.setShippingMethod(SHIPPING_STANDARD);
        order.setPaymentMethod(request.paymentMethod());
        order.setPaymentStatus("PENDING");
        order.setShippingAddressSnapshot(addressSnapshot(address));
        order.setIdempotencyKey(idempotencyKey);
        order.setPlacedAt(Instant.now());

        Order saved;
        try {
            saved = orderRepository.saveAndFlush(order);
        } catch (DataIntegrityViolationException ex) {
            throw new CheckoutException(HttpStatus.CONFLICT, "Conflict", "Order could not be placed. Retry with a new Idempotency-Key.");
        }
        lines.forEach(line -> line.setOrderId(saved.getId()));
        orderItemRepository.saveAllAndFlush(lines);
        lines.forEach(line -> inventory.recordMovement(line.getVariantId(), "RESERVE", line.getQuantity(),
                saved.getId(), null, principal.id()));

        OrderStatusHistory history = new OrderStatusHistory();
        history.setOrderId(saved.getId());
        history.setFromStatus(null);
        history.setToStatus("PLACED");
        history.setActorType("CUSTOMER");
        history.setActorId(principal.id());
        history.setReason("Order placed");
        history.setMetadata(Map.<String, Object>of("paymentMethod", request.paymentMethod(), "shippingMethod", SHIPPING_STANDARD));
        historyRepository.saveAndFlush(history);

        cart.setStatus(CartStatus.CONVERTED);
        cartRepository.saveAndFlush(cart);

        audit.audit(principal.id(), principal.email(), "ORDER_PLACED", "ORDER", saved.getOrderNumber(),
                Map.of("grandTotal", grandTotal.toPlainString(), "currency", "INR",
                        "paymentMethod", request.paymentMethod()), httpRequest);
        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<OrderResponse> listOrders(AuthUserPrincipal principal) {
        return orderRepository.findByCustomerIdOrderByPlacedAtDesc(principal.id()).stream()
                .map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public OrderResponse getOrder(AuthUserPrincipal principal, String orderNumber) {
        Order order = orderRepository.findByOrderNumberAndCustomerId(orderNumber, principal.id())
                .orElseThrow(() -> new CheckoutException(HttpStatus.NOT_FOUND, "Not Found", "Order not found."));
        return toResponse(order);
    }

    private List<String> enabledPaymentMethods() {
        return properties.codEnabled() ? List.of(PAYMENT_COD) : List.of();
    }

    private ProductVariant activeVariant(UUID variantId) {
        ProductVariant variant = variantRepository.findById(variantId)
                .orElseThrow(() -> new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Cart variant is no longer available."));
        if (variant.getDeletedAt() != null || variant.getStatus() != CatalogStatus.ACTIVE || !"INR".equals(variant.getCurrency())) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Cart variant is no longer available.");
        }
        return variant;
    }

    private Product activeProduct(UUID productId) {
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Cart product is no longer available."));
        if (product.getDeletedAt() != null || product.getStatus() != CatalogStatus.ACTIVE) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Cart product is no longer available.");
        }
        return product;
    }

    private Category activeCategory(UUID categoryId) {
        Category category = categoryRepository.findById(categoryId)
                .orElseThrow(() -> new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Product category is no longer available."));
        if (category.getDeletedAt() != null || category.getStatus() != com.sanvimasale.store.catalog.entity.CategoryStatus.ACTIVE) {
            throw new CheckoutException(HttpStatus.BAD_REQUEST, "Bad Request", "Product category is no longer available.");
        }
        return category;
    }

    private String generateOrderNumber() {
        String date = Instant.now().atZone(java.time.ZoneOffset.UTC).format(DATE_FMT);
        byte[] bytes = new byte[5];
        RANDOM.nextBytes(bytes);
        StringBuilder hex = new StringBuilder(10);
        for (byte b : bytes) hex.append(String.format("%02X", b));
        return "SANVI-" + date + "-" + hex;
    }

    private Map<String, Object> addressSnapshot(CustomerAddress a) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("label", a.getLabel());
        snapshot.put("fullName", a.getFullName());
        snapshot.put("phone", a.getPhone());
        snapshot.put("line1", a.getLine1());
        snapshot.put("line2", a.getLine2());
        snapshot.put("city", a.getCity());
        snapshot.put("state", a.getState());
        snapshot.put("postalCode", a.getPostalCode());
        snapshot.put("country", a.getCountry());
        return snapshot;
    }

    private void apply(CustomerAddress address, UUID userId, AddressRequest request) {
        address.setUserId(userId);
        address.setLabel(request.label().trim());
        address.setFullName(request.fullName().trim());
        address.setPhone(request.phone().trim());
        address.setLine1(request.line1().trim());
        address.setLine2(request.line2() == null ? null : request.line2().trim());
        address.setCity(request.city().trim());
        address.setState(request.state().trim());
        address.setPostalCode(request.postalCode().trim());
        address.setCountry("IN");
        address.setDefault(Boolean.TRUE.equals(request.isDefault()));
    }

    private AddressResponse toResponse(CustomerAddress a) {
        return new AddressResponse(a.getId(), a.getLabel(), a.getFullName(), a.getPhone(),
                a.getLine1(), a.getLine2(), a.getCity(), a.getState(), a.getPostalCode(),
                a.getCountry(), a.isDefault());
    }

    public OrderResponse describe(Order order) {
        return toResponse(order);
    }

    private OrderResponse toResponse(Order order) {
        List<OrderItemResponse> items = orderItemRepository.findByOrderIdOrderByIdAsc(order.getId()).stream()
                .map(i -> new OrderItemResponse(i.getProductId(), i.getVariantId(), i.getSkuSnapshot(),
                        i.getNameSnapshot(), i.getVariantTitleSnapshot(), i.getQuantity(), i.getUnitPrice(),
                        i.getMrpSnapshot(), i.getTaxableValue(), i.getTaxAmount(), i.getDiscountAmount(),
                        i.getLineTotal(), i.getGstRate(), i.getHsnCode(), i.getCurrency()))
                .toList();
        List<OrderStatusHistoryResponse> history = historyRepository.findByOrderIdOrderByCreatedAtAsc(order.getId()).stream()
                .map(h -> new OrderStatusHistoryResponse(h.getFromStatus(), h.getToStatus(),
                        h.getActorType(), h.getReason(), h.getCreatedAt()))
                .toList();
        return new OrderResponse(order.getOrderNumber(), order.getStatus(), order.getCurrency(),
                order.getSubtotal(), order.getDiscountTotal(), order.getTaxTotal(), order.getShippingTotal(),
                order.getGrandTotal(), order.getShippingMethod(), order.getPaymentMethod(), order.getPaymentStatus(),
                order.getShippingAddressSnapshot(), items, history, order.getPlacedAt(),
                order.getCourierName(), order.getTrackingNumber());
    }

    private BigDecimal scale(BigDecimal value) {
        return value.setScale(2, RoundingMode.HALF_UP);
    }
}
