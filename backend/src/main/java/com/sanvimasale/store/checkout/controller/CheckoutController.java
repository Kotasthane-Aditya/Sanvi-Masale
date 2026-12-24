package com.sanvimasale.store.checkout.controller;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.checkout.dto.CheckoutOptionsResponse;
import com.sanvimasale.store.checkout.dto.CheckoutRequest;
import com.sanvimasale.store.checkout.dto.OrderResponse;
import com.sanvimasale.store.checkout.service.CheckoutService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/checkout")
@PreAuthorize("hasRole('CUSTOMER')")
public class CheckoutController {

    private final CheckoutService checkoutService;

    public CheckoutController(CheckoutService checkoutService) {
        this.checkoutService = checkoutService;
    }

    @GetMapping("/options")
    public CheckoutOptionsResponse options() {
        return checkoutService.options();
    }

    @PostMapping
    public ResponseEntity<OrderResponse> checkout(@AuthenticationPrincipal AuthUserPrincipal principal,
                                                  @Valid @RequestBody CheckoutRequest request,
                                                  @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey,
                                                  HttpServletRequest httpRequest) {
        OrderResponse order = checkoutService.checkout(principal, request, idempotencyKey, httpRequest);
        return ResponseEntity.status(HttpStatus.CREATED).body(order);
    }
}
