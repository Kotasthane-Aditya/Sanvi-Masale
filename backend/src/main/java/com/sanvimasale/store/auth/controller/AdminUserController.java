package com.sanvimasale.store.auth.controller;

import com.sanvimasale.store.auth.dto.UserResponse;
import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admin/users")
@PreAuthorize("hasRole('SUPER_ADMIN') and hasAuthority('user:manage')")
public class AdminUserController {

    private final AuthService authService;

    public AdminUserController(AuthService authService) {
        this.authService = authService;
    }

    @GetMapping
    public ResponseEntity<List<UserResponse>> list() {
        return ResponseEntity.ok(authService.listUsers());
    }

    @PostMapping("/{userId}/roles")
    public ResponseEntity<UserResponse> assignRole(@PathVariable UUID userId,
                                                   @RequestParam String role,
                                                   @AuthenticationPrincipal AuthUserPrincipal principal,
                                                   HttpServletRequest request) {
        return ResponseEntity.ok(authService.assignRole(userId, role, principal, request));
    }
}
