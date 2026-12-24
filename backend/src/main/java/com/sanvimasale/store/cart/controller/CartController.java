package com.sanvimasale.store.cart.controller;

import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.cart.dto.AddCartItemRequest;
import com.sanvimasale.store.cart.dto.CartResponse;
import com.sanvimasale.store.cart.dto.UpdateCartItemRequest;
import com.sanvimasale.store.cart.service.CartService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/cart")
@PreAuthorize("hasRole('CUSTOMER')")
public class CartController {

    private final CartService cartService;

    public CartController(CartService cartService) {
        this.cartService = cartService;
    }

    @GetMapping
    public CartResponse getCart(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return cartService.getMyCart(principal);
    }

    @PostMapping("/items")
    public CartResponse addItem(@AuthenticationPrincipal AuthUserPrincipal principal,
                                @Valid @RequestBody AddCartItemRequest request) {
        return cartService.addItem(principal, request);
    }

    @PatchMapping("/items/{itemId}")
    public CartResponse updateItem(@AuthenticationPrincipal AuthUserPrincipal principal,
                                   @PathVariable UUID itemId,
                                   @Valid @RequestBody UpdateCartItemRequest request) {
        return cartService.updateItem(principal, itemId, request);
    }

    @DeleteMapping("/items/{itemId}")
    public CartResponse removeItem(@AuthenticationPrincipal AuthUserPrincipal principal,
                                   @PathVariable UUID itemId) {
        return cartService.removeItem(principal, itemId);
    }

    @DeleteMapping
    public ResponseEntity<CartResponse> clear(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return ResponseEntity.ok(cartService.clear(principal));
    }
}
