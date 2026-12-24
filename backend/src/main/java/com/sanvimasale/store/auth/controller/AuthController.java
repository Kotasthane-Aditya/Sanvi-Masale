package com.sanvimasale.store.auth.controller;

import com.sanvimasale.store.auth.dto.AuthResponse;
import com.sanvimasale.store.auth.dto.ChangePasswordRequest;
import com.sanvimasale.store.auth.dto.LoginRequest;
import com.sanvimasale.store.auth.dto.MessageResponse;
import com.sanvimasale.store.auth.dto.RegisterRequest;
import com.sanvimasale.store.auth.dto.UserResponse;
import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.auth.security.RefreshTokenCookieService;
import com.sanvimasale.store.auth.service.AuthException;
import com.sanvimasale.store.auth.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final AuthService authService;
    private final RefreshTokenCookieService cookieService;

    public AuthController(AuthService authService, RefreshTokenCookieService cookieService) {
        this.authService = authService;
        this.cookieService = cookieService;
    }

    @PostMapping("/register")
    public ResponseEntity<AuthResponse> register(@Valid @RequestBody RegisterRequest request, HttpServletRequest httpRequest, HttpServletResponse response) {
        AuthService.AuthResult result = authService.register(request, httpRequest);
        setCookies(response, result.refreshToken());
        return ResponseEntity.status(HttpStatus.CREATED).body(result.response());
    }

    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest httpRequest, HttpServletResponse response) {
        AuthService.AuthResult result = authService.login(request, httpRequest);
        setCookies(response, result.refreshToken());
        return ResponseEntity.ok(result.response());
    }

    @PostMapping("/refresh")
    public ResponseEntity<AuthResponse> refresh(HttpServletRequest httpRequest, HttpServletResponse response) {
        requireCsrf(httpRequest);
        String refreshToken = cookieService.readRefreshToken(httpRequest)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", "Refresh token is required."));
        AuthService.AuthResult result = authService.refresh(refreshToken, httpRequest);
        setCookies(response, result.refreshToken());
        return ResponseEntity.ok(result.response());
    }

    @PostMapping("/logout")
    public ResponseEntity<MessageResponse> logout(HttpServletRequest httpRequest, HttpServletResponse response,
                                                  @AuthenticationPrincipal AuthUserPrincipal principal) {
        requireCsrfForCookieLogout(httpRequest);
        String refreshToken = cookieService.readRefreshToken(httpRequest).orElse(null);
        MessageResponse message = authService.logout(refreshToken, principal, httpRequest);
        cookieService.clearRefreshCookie(response);
        cookieService.clearCsrfCookie(response);
        return ResponseEntity.ok(message);
    }

    @PostMapping("/logout-all")
    public ResponseEntity<MessageResponse> logoutAll(@AuthenticationPrincipal AuthUserPrincipal principal,
                                                     HttpServletRequest httpRequest,
                                                     HttpServletResponse response) {
        requireCsrf(httpRequest);
        MessageResponse message = authService.logoutAll(principal, httpRequest);
        cookieService.clearRefreshCookie(response);
        cookieService.clearCsrfCookie(response);
        return ResponseEntity.ok(message);
    }

    @GetMapping("/me")
    public ResponseEntity<UserResponse> me(@AuthenticationPrincipal AuthUserPrincipal principal) {
        return ResponseEntity.ok(authService.me(principal));
    }

    @PostMapping("/change-password")
    public ResponseEntity<MessageResponse> changePassword(@AuthenticationPrincipal AuthUserPrincipal principal,
                                                          @Valid @RequestBody ChangePasswordRequest request,
                                                          HttpServletRequest httpRequest,
                                                          HttpServletResponse response) {
        requireCsrf(httpRequest);
        MessageResponse message = authService.changePassword(principal, request, httpRequest);
        cookieService.clearRefreshCookie(response);
        cookieService.clearCsrfCookie(response);
        return ResponseEntity.ok(message);
    }

    private void setCookies(HttpServletResponse response, String refreshToken) {
        cookieService.setRefreshCookie(response, refreshToken, Duration.ofSeconds(authService.refreshTokenTtlSeconds()));
        cookieService.setCsrfCookie(response);
    }

    private void requireCsrf(HttpServletRequest request) {
        if (!cookieService.isValidCsrf(request)) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Forbidden", "Invalid CSRF token.");
        }
    }

    private void requireCsrfForCookieLogout(HttpServletRequest request) {
        boolean hasRefreshCookie = cookieService.readRefreshToken(request).isPresent();
        if (hasRefreshCookie) {
            requireCsrf(request);
        }
    }
}
