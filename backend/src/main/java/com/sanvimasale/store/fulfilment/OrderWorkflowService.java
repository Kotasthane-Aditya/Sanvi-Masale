package com.sanvimasale.store.fulfilment;

import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.repository.UserRepository;
import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.auth.service.AuthAuditService;
import com.sanvimasale.store.checkout.entity.Order;
import com.sanvimasale.store.checkout.entity.OrderItem;
import com.sanvimasale.store.checkout.entity.OrderStatusHistory;
import com.sanvimasale.store.checkout.repository.OrderItemRepository;
import com.sanvimasale.store.checkout.repository.OrderRepository;
import com.sanvimasale.store.checkout.repository.OrderStatusHistoryRepository;
import com.sanvimasale.store.checkout.service.CheckoutService;
import com.sanvimasale.store.inventory.InventoryRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class OrderWorkflowService {

    private final OrderRepository orders;
    private final OrderItemRepository orderItems;
    private final OrderStatusHistoryRepository history;
    private final InventoryRepository inventory;
    private final UserRepository users;
    private final CheckoutService checkout;
    private final AuthAuditService audit;

    public OrderWorkflowService(OrderRepository orders, OrderItemRepository orderItems,
                                OrderStatusHistoryRepository history, InventoryRepository inventory,
                                UserRepository users, CheckoutService checkout, AuthAuditService audit) {
        this.orders = orders;
        this.orderItems = orderItems;
        this.history = history;
        this.inventory = inventory;
        this.users = users;
        this.checkout = checkout;
        this.audit = audit;
    }

    private static final List<String> OPEN = List.of("PLACED", "CONFIRMED", "PICKING", "PACKED", "DISPATCHED");
    private static final List<String> FINISHED = List.of("DELIVERED", "CANCELLED");

    /**
     * Every order still waiting for work, plus the newest 200 finished ones, newest first.
     * Optionally limited to some statuses. A waiting order must never drop off a staff screen.
     */
    @Transactional(readOnly = true)
    public List<StaffOrderResponse> list(List<String> statuses) {
        boolean all = statuses == null || statuses.isEmpty();
        List<String> open = all ? OPEN : OPEN.stream().filter(statuses::contains).toList();
        List<String> finished = all ? FINISHED : FINISHED.stream().filter(statuses::contains).toList();
        List<Order> found = new java.util.ArrayList<>();
        if (!open.isEmpty()) found.addAll(orders.findByStatusInOrderByPlacedAtDesc(open));
        if (!finished.isEmpty()) found.addAll(orders.findTop200ByStatusInOrderByPlacedAtDesc(finished));
        found.sort(java.util.Comparator.comparing(Order::getPlacedAt).reversed());
        Map<java.util.UUID, User> customers = users.findAllById(found.stream().map(Order::getCustomerId).toList())
                .stream().collect(Collectors.toMap(User::getId, u -> u));
        return found.stream().map(o -> describe(o, customers.get(o.getCustomerId()))).toList();
    }

    @Transactional(readOnly = true)
    public StaffOrderResponse get(String orderNumber) {
        Order order = orders.findByOrderNumber(orderNumber).orElseThrow(this::notFound);
        return describe(order, users.findById(order.getCustomerId()).orElse(null));
    }

    @Transactional
    public StaffOrderResponse apply(String orderNumber, OrderAction action, AuthUserPrincipal actor, String actorType,
                                    String reason, String courierName, String trackingNumber,
                                    HttpServletRequest request) {
        Order order = orders.findForUpdate(orderNumber).orElseThrow(this::notFound);
        transition(order, action, actor, actorType, reason, courierName, trackingNumber, request);
        return describe(order, users.findById(order.getCustomerId()).orElse(null));
    }

    /** A customer may cancel their own order until the store confirms it. */
    @Transactional
    public void cancelByCustomer(String orderNumber, AuthUserPrincipal customer, HttpServletRequest request) {
        Order order = orders.findForUpdate(orderNumber)
                .filter(o -> o.getCustomerId().equals(customer.id()))
                .orElseThrow(this::notFound);
        if (!"PLACED".equals(order.getStatus())) {
            throw new FulfilmentException(HttpStatus.CONFLICT,
                    "This order is already being processed. Please contact the store to cancel it.");
        }
        transition(order, OrderAction.CANCEL, customer, "CUSTOMER", "Cancelled by customer", null, null, request);
    }

    private void transition(Order order, OrderAction action, AuthUserPrincipal actor, String actorType,
                            String reason, String courierName, String trackingNumber, HttpServletRequest request) {
        String from = order.getStatus();
        if (!action.allowedFrom(from)) {
            throw new FulfilmentException(HttpStatus.CONFLICT,
                    "An order in status " + from + " cannot move to " + action.target() + ".");
        }
        if (action == OrderAction.DISPATCH || action == OrderAction.CANCEL) {
            moveStock(order, action, actor);
        }
        if (action == OrderAction.DISPATCH) {
            order.setCourierName(courierName);
            order.setTrackingNumber(trackingNumber);
        }
        if (action == OrderAction.DELIVER && "COD".equals(order.getPaymentMethod())) {
            order.setPaymentStatus("PAID");
        }
        order.setStatus(action.target());
        orders.saveAndFlush(order);

        OrderStatusHistory entry = new OrderStatusHistory();
        entry.setOrderId(order.getId());
        entry.setFromStatus(from);
        entry.setToStatus(action.target());
        entry.setActorType(actorType);
        entry.setActorId(actor.id());
        entry.setReason(reason == null || reason.isBlank() ? action.description() : reason.trim());
        history.saveAndFlush(entry);

        audit.audit(actor.id(), actor.email(), "ORDER_" + action.name(), "ORDER", order.getOrderNumber(),
                Map.of("from", from, "to", action.target()), request);
    }

    private void moveStock(Order order, OrderAction action, AuthUserPrincipal actor) {
        List<OrderItem> items = Stream.of(order)
                .flatMap(o -> orderItems.findByOrderIdOrderByIdAsc(o.getId()).stream())
                .sorted(Comparator.comparing(OrderItem::getVariantId))
                .toList();
        for (OrderItem item : items) {
            if (action == OrderAction.DISPATCH) {
                if (!inventory.dispatch(item.getVariantId(), item.getQuantity())) {
                    throw new FulfilmentException(HttpStatus.CONFLICT,
                            "Not enough reserved stock to dispatch " + item.getSkuSnapshot() + ".");
                }
                inventory.recordMovement(item.getVariantId(), "DISPATCH", item.getQuantity(), order.getId(), null, actor.id());
            } else if (inventory.release(item.getVariantId(), item.getQuantity())) {
                inventory.recordMovement(item.getVariantId(), "RELEASE", item.getQuantity(), order.getId(), null, actor.id());
            }
        }
    }

    private StaffOrderResponse describe(Order order, User customer) {
        String name = customer == null ? "" : Stream.of(customer.getFirstName(), customer.getLastName())
                .filter(s -> s != null && !s.isBlank()).collect(Collectors.joining(" "));
        return new StaffOrderResponse(name, customer == null ? "" : customer.getEmail(), checkout.describe(order));
    }

    private FulfilmentException notFound() {
        return new FulfilmentException(HttpStatus.NOT_FOUND, "Order not found.");
    }
}
