package com.sanvimasale.store.checkout.controller;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.checkout.dto.OrderResponse;
import com.sanvimasale.store.checkout.service.CheckoutService;
import com.sanvimasale.store.fulfilment.OrderWorkflowService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orders")
@PreAuthorize("hasRole('CUSTOMER')")
public class OrderController {

    private final CheckoutService checkoutService;

    private final OrderWorkflowService workflow;

    public OrderController(CheckoutService checkoutService, OrderWorkflowService workflow) {
        this.checkoutService = checkoutService;
        this.workflow = workflow;
    }

    @PostMapping("/{orderNumber}/cancel")
    public OrderResponse cancel(@AuthenticationPrincipal AuthUserPrincipal principal,
                                @PathVariable String orderNumber, HttpServletRequest request) {
        workflow.cancelByCustomer(orderNumber, principal, request);
        return checkoutService.getOrder(principal, orderNumber);
    }

    @GetMapping
    public List<OrderResponse> list(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return checkoutService.listOrders(principal);
    }

    @GetMapping("/{orderNumber}")
    public OrderResponse get(@AuthenticationPrincipal AuthUserPrincipal principal,
                             @PathVariable String orderNumber) {
        return checkoutService.getOrder(principal, orderNumber);
    }
}
