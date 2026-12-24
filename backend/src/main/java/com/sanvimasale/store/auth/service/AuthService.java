package com.sanvimasale.store.auth.service;

import com.sanvimasale.store.auth.dto.AuthResponse;
import com.sanvimasale.store.auth.dto.ChangePasswordRequest;
import com.sanvimasale.store.auth.dto.LoginRequest;
import com.sanvimasale.store.auth.dto.MessageResponse;
import com.sanvimasale.store.auth.dto.RegisterRequest;
import com.sanvimasale.store.auth.dto.UserResponse;
import com.sanvimasale.store.auth.entity.RefreshToken;
import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.entity.UserStatus;
import com.sanvimasale.store.auth.repository.RefreshTokenRepository;
import com.sanvimasale.store.auth.repository.RoleRepository;
import com.sanvimasale.store.auth.repository.UserRepository;
import com.sanvimasale.store.auth.security.AuthUserPrincipal;
import com.sanvimasale.store.auth.security.ClientIpResolver;
import com.sanvimasale.store.auth.security.JwtService;
import com.sanvimasale.store.auth.security.LoginRateLimiter;
import com.sanvimasale.store.auth.security.TokenHashing;
import com.sanvimasale.store.config.AuthProperties;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
public class AuthService {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String GENERIC_AUTH_FAILURE = "Invalid email or password.";
    private static final String GENERIC_REGISTRATION_FAILURE = "Registration could not be completed.";

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final AuthProperties properties;
    private final AuthAuditService auditService;
    private final LoginRateLimiter rateLimiter;
    private final ClientIpResolver clientIpResolver;
    private final AccessTokenRevocationService accessTokenRevocationService;

    public AuthService(UserRepository userRepository, RoleRepository roleRepository,
                       RefreshTokenRepository refreshTokenRepository, PasswordEncoder passwordEncoder,
                       JwtService jwtService, AuthProperties properties,
                       AuthAuditService auditService, LoginRateLimiter rateLimiter,
                       ClientIpResolver clientIpResolver,
                       AccessTokenRevocationService accessTokenRevocationService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.properties = properties;
        this.auditService = auditService;
        this.rateLimiter = rateLimiter;
        this.clientIpResolver = clientIpResolver;
        this.accessTokenRevocationService = accessTokenRevocationService;
    }

    @Transactional
    public AuthResult register(RegisterRequest request, HttpServletRequest httpRequest) {
        String email = normalizeEmail(request.email());
        enforceRegisterLimit(email, clientIpResolver.resolve(httpRequest));
        if (userRepository.existsByEmailIgnoreCase(email)) {
            auditService.recordLogin(null, email, "REGISTER", false, "EMAIL_ALREADY_EXISTS", httpRequest);
            throw new AuthException(HttpStatus.CONFLICT, "Conflict", GENERIC_REGISTRATION_FAILURE);
        }
        Role customerRole = roleRepository.findByCode("CUSTOMER")
                .orElseThrow(() -> new AuthException(HttpStatus.INTERNAL_SERVER_ERROR, "Configuration Error", "Default role is not configured."));

        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setFirstName(request.firstName().trim());
        user.setLastName(request.lastName() == null ? null : request.lastName().trim());
        user.setPhone(request.phone() == null ? null : request.phone().trim());
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordChangedAt(Instant.now());
        user.setRoles(new HashSet<>(Set.of(customerRole)));
        user = userRepository.save(user);

        auditService.audit(user.getId(), user.getEmail(), "AUTH_REGISTER", "USER", user.getId().toString(),
                Map.of("roles", List.of("CUSTOMER")), httpRequest);
        auditService.recordLogin(user.getId(), user.getEmail(), "REGISTER", true, null, httpRequest);
        return issueTokens(user, httpRequest);
    }

    @Transactional(noRollbackFor = AuthException.class)
    public AuthResult login(LoginRequest request, HttpServletRequest httpRequest) {
        String email = normalizeEmail(request.email());
        enforceLoginLimit(email, clientIpResolver.resolve(httpRequest));

        User user = userRepository.findByEmailIgnoreCaseAndDeletedAtIsNullForUpdate(email).orElse(null);
        if (user == null) {
            passwordEncoder.matches(request.password(), "$argon2id$v=19$m=16384,t=2,p=1$AAAAAAAAAAAAAAAAAAAAAA$AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA");
            auditService.recordLogin(null, email, "LOGIN", false, "INVALID_CREDENTIALS", httpRequest);
            throw invalidCredentials();
        }

        Instant now = Instant.now();
        if (user.isLocked(now)) {
            auditService.recordLogin(user.getId(), email, "LOGIN", false, "ACCOUNT_LOCKED", httpRequest);
            throw invalidCredentials();
        }
        if (user.getStatus() == UserStatus.DISABLED || user.getDeletedAt() != null) {
            auditService.recordLogin(user.getId(), email, "LOGIN", false, "ACCOUNT_DISABLED", httpRequest);
            throw invalidCredentials();
        }
        if (user.getStatus() == UserStatus.LOCKED && user.getLockedUntil() != null && !user.getLockedUntil().isAfter(now)) {
            user.setStatus(UserStatus.ACTIVE);
            user.setLockedUntil(null);
            user.setFailedLoginAttempts(0);
        }

        if (!passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            registerFailedLogin(user, email, httpRequest, now);
            throw invalidCredentials();
        }

        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setStatus(UserStatus.ACTIVE);
        user.setLastLoginAt(now);
        userRepository.save(user);
        auditService.recordLogin(user.getId(), email, "LOGIN", true, null, httpRequest);
        auditService.audit(user.getId(), user.getEmail(), "AUTH_LOGIN", "USER", user.getId().toString(), Map.of(), httpRequest);
        return issueTokens(user, httpRequest);
    }

    @Transactional(noRollbackFor = AuthException.class)
    public AuthResult refresh(String rawRefreshToken, HttpServletRequest httpRequest) {
        if (rawRefreshToken == null || rawRefreshToken.isBlank()) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", "Refresh token is required.");
        }
        enforceRefreshLimit(clientIpResolver.resolve(httpRequest));
        String hash = TokenHashing.sha256(rawRefreshToken);
        RefreshToken existing = refreshTokenRepository.findByTokenHashForUpdate(hash)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", "Invalid refresh token."));

        Instant now = Instant.now();
        if (!existing.isActive(now)) {
            if (existing.getRevokedAt() != null) {
                refreshTokenRepository.revokeAllActiveByFamily(existing.getTokenFamily(), now, "TOKEN_REUSE_DETECTED");
                auditService.audit(existing.getUser().getId(), existing.getUser().getEmail(), "AUTH_REFRESH_REUSE", "REFRESH_TOKEN",
                        existing.getId().toString(), Map.of("family", existing.getTokenFamily().toString()), httpRequest);
            }
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", "Invalid refresh token.");
        }

        User user = existing.getUser();
        ensureUserActive(user);

        existing.setRevokedAt(now);
        existing.setRevokedReason("ROTATED");
        RawRefreshToken replacement = createRefreshToken(user, existing.getTokenFamily(), httpRequest);
        refreshTokenRepository.save(replacement.entity());
        existing.setReplacedByTokenId(replacement.entity().getId());
        refreshTokenRepository.save(existing);

        auditService.audit(user.getId(), user.getEmail(), "AUTH_REFRESH", "USER", user.getId().toString(), Map.of(), httpRequest);
        return toAuthResult(user, replacement.raw());
    }

    @Transactional
    public MessageResponse logout(String rawRefreshToken, AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        if (principal != null) {
            accessTokenRevocationService.revoke(principal.tokenJti(), principal.id(), principal.tokenExpiresAt(), "LOGOUT");
        }
        if (rawRefreshToken != null && !rawRefreshToken.isBlank()) {
            String hash = TokenHashing.sha256(rawRefreshToken);
            refreshTokenRepository.findByTokenHashForUpdate(hash).ifPresent(token -> {
                if (principal == null || token.getUser().getId().equals(principal.id())) {
                    token.setRevokedAt(Instant.now());
                    token.setRevokedReason("LOGOUT");
                    refreshTokenRepository.save(token);
                    auditService.audit(token.getUser().getId(), token.getUser().getEmail(), "AUTH_LOGOUT", "REFRESH_TOKEN",
                            token.getId().toString(), Map.of(), httpRequest);
                }
            });
        }
        if (principal != null) {
            auditService.audit(principal.id(), principal.email(), "AUTH_LOGOUT", "USER", principal.id().toString(), Map.of(), httpRequest);
        }
        return new MessageResponse("Logged out.");
    }

    @Transactional
    public MessageResponse logoutAll(AuthUserPrincipal principal, HttpServletRequest httpRequest) {
        User user = getActiveUser(principal.id());
        accessTokenRevocationService.revoke(principal.tokenJti(), principal.id(), principal.tokenExpiresAt(), "LOGOUT_ALL");
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), Instant.now(), "LOGOUT_ALL");
        auditService.audit(user.getId(), user.getEmail(), "AUTH_LOGOUT_ALL", "USER", user.getId().toString(), Map.of(), httpRequest);
        return new MessageResponse("All sessions logged out.");
    }

    @Transactional
    public MessageResponse changePassword(AuthUserPrincipal principal, ChangePasswordRequest request, HttpServletRequest httpRequest) {
        User user = getActiveUser(principal.id());
        if (!passwordEncoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Bad Request", "Current password is incorrect.");
        }
        if (passwordEncoder.matches(request.newPassword(), user.getPasswordHash())) {
            throw new AuthException(HttpStatus.BAD_REQUEST, "Bad Request", "New password must be different.");
        }
        user.setPasswordHash(passwordEncoder.encode(request.newPassword()));
        user.setPasswordChangedAt(Instant.now());
        user.setMustChangePassword(false);
        user.setTokenVersion(user.getTokenVersion() + 1);
        userRepository.save(user);
        accessTokenRevocationService.revoke(principal.tokenJti(), principal.id(), principal.tokenExpiresAt(), "PASSWORD_CHANGED");
        refreshTokenRepository.revokeAllActiveByUserId(user.getId(), Instant.now(), "PASSWORD_CHANGED");
        auditService.audit(user.getId(), user.getEmail(), "AUTH_PASSWORD_CHANGED", "USER", user.getId().toString(), Map.of(), httpRequest);
        return new MessageResponse("Password changed. Please log in again.");
    }

    @Transactional(readOnly = true)
    public UserResponse me(AuthUserPrincipal principal) {
        return toUserResponse(getActiveUser(principal.id()));
    }

    @Transactional(readOnly = true)
    public List<UserResponse> listUsers() {
        return userRepository.findAll().stream()
                .filter(u -> u.getDeletedAt() == null)
                .map(this::toUserResponse)
                .toList();
    }

    @Transactional
    public UserResponse assignRole(UUID userId, String roleCode, AuthUserPrincipal actor, HttpServletRequest httpRequest) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Not Found", "User not found."));
        Role role = roleRepository.findByCode(roleCode.toUpperCase(Locale.ROOT))
                .orElseThrow(() -> new AuthException(HttpStatus.NOT_FOUND, "Not Found", "Role not found."));

        if (role.getCode().equals("SUPER_ADMIN") && actor.roles().stream().noneMatch(r -> r.equals("SUPER_ADMIN"))) {
            throw new AuthException(HttpStatus.FORBIDDEN, "Forbidden", "Only SUPER_ADMIN can assign SUPER_ADMIN role.");
        }

        user.getRoles().add(role);
        user.setTokenVersion(user.getTokenVersion() + 1); // force re-auth/claim refresh
        userRepository.save(user);
        auditService.audit(actor.id(), actor.email(), "AUTH_ROLE_ASSIGNED", "USER", user.getId().toString(),
                Map.of("role", role.getCode()), httpRequest);
        return toUserResponse(user);
    }

    public long refreshTokenTtlSeconds() {
        return properties.refreshTokenTtlSeconds();
    }

    private void registerFailedLogin(User user, String email, HttpServletRequest httpRequest, Instant now) {
        int attempts = user.getFailedLoginAttempts() + 1;
        user.setFailedLoginAttempts(attempts);
        if (attempts >= properties.maxFailedLoginAttempts()) {
            user.setStatus(UserStatus.LOCKED);
            user.setLockedUntil(now.plusSeconds(properties.lockoutMinutes() * 60));
            auditService.recordLogin(user.getId(), email, "LOGIN", false, "ACCOUNT_LOCKED", httpRequest);
        } else {
            auditService.recordLogin(user.getId(), email, "LOGIN", false, "INVALID_CREDENTIALS", httpRequest);
        }
        userRepository.save(user);
    }

    private AuthResult issueTokens(User user, HttpServletRequest request) {
        RawRefreshToken refreshToken = createRefreshToken(user, UUID.randomUUID(), request);
        refreshTokenRepository.save(refreshToken.entity());
        return toAuthResult(user, refreshToken.raw());
    }

    private RawRefreshToken createRefreshToken(User user, UUID family, HttpServletRequest request) {
        String raw = generateOpaqueToken();
        RefreshToken token = new RefreshToken();
        token.setUser(user);
        token.setTokenFamily(family);
        token.setTokenHash(TokenHashing.sha256(raw));
        token.setExpiresAt(Instant.now().plusSeconds(properties.refreshTokenTtlSeconds()));
        token.setCreatedByIp(clientIpResolver.resolve(request));
        token.setUserAgent(request == null ? null : trim(request.getHeader("User-Agent"), 512));
        return new RawRefreshToken(token, raw);
    }

    private AuthResult toAuthResult(User user, String rawRefreshToken) {
        JwtService.AccessToken accessToken = jwtService.generateAccessToken(user);
        return new AuthResult(new AuthResponse(accessToken.value(), "Bearer", jwtService.accessTokenTtlSeconds(), toUserResponse(user)), rawRefreshToken);
    }

    private User getActiveUser(UUID userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", "Authentication required."));
        ensureUserActive(user);
        return user;
    }

    private void ensureUserActive(User user) {
        if (user.getDeletedAt() != null || user.getStatus() == UserStatus.DISABLED) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", GENERIC_AUTH_FAILURE);
        }
        if (user.isLocked(Instant.now())) {
            throw new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", GENERIC_AUTH_FAILURE);
        }
    }

    private UserResponse toUserResponse(User user) {
        List<String> roles = user.getRoles().stream().map(Role::getCode).sorted().toList();
        return new UserResponse(user.getId(), user.getEmail(), user.getFirstName(), user.getLastName(), user.getPhone(), user.getStatus().name(), user.isMustChangePassword(), roles);
    }

    private void enforceRegisterLimit(String email, String ip) {
        if (!rateLimiter.allowRegister(email, ip)) {
            throw tooManyRequests();
        }
    }

    private void enforceLoginLimit(String email, String ip) {
        if (!rateLimiter.allowLogin(email, ip)) {
            throw tooManyRequests();
        }
    }

    private void enforceRefreshLimit(String ip) {
        if (!rateLimiter.allowRefresh(ip)) {
            throw tooManyRequests();
        }
    }

    private AuthException tooManyRequests() {
        return new AuthException(HttpStatus.TOO_MANY_REQUESTS, "Too Many Requests", "Too many requests. Please try again later.");
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String generateOpaqueToken() {
        byte[] bytes = new byte[64];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private String trim(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }

    private AuthException invalidCredentials() {
        return new AuthException(HttpStatus.UNAUTHORIZED, "Unauthorized", GENERIC_AUTH_FAILURE);
    }

    private record RawRefreshToken(RefreshToken entity, String raw) {}
    public record AuthResult(AuthResponse response, String refreshToken) {}
}
