package com.sanvimasale.store.auth.service;

import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.entity.UserStatus;
import com.sanvimasale.store.auth.repository.RoleRepository;
import com.sanvimasale.store.auth.repository.UserRepository;
import com.sanvimasale.store.config.AuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

@Component
public class SuperAdminBootstrapService implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SuperAdminBootstrapService.class);

    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthProperties properties;
    private final AuthAuditService auditService;

    public SuperAdminBootstrapService(UserRepository userRepository, RoleRepository roleRepository,
                                      PasswordEncoder passwordEncoder, AuthProperties properties,
                                      AuthAuditService auditService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.auditService = auditService;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        String email = normalize(properties.bootstrapAdminEmail());
        String password = properties.bootstrapAdminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return; // bootstrap not configured
        }
        if (password.length() < 12) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_PASSWORD must be at least 12 characters");
        }

        boolean superAdminExists = userRepository.findAll().stream()
                .flatMap(u -> u.getRoles().stream())
                .anyMatch(r -> "SUPER_ADMIN".equals(r.getCode()));
        if (superAdminExists) {
            log.info("SUPER_ADMIN bootstrap skipped: SUPER_ADMIN already exists");
            return;
        }

        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new IllegalStateException("BOOTSTRAP_ADMIN_EMAIL already exists; refusing to auto-promote");
        }

        Role superAdminRole = roleRepository.findByCode("SUPER_ADMIN")
                .orElseThrow(() -> new IllegalStateException("SUPER_ADMIN role is not configured"));
        User user = new User();
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(password));
        user.setFirstName("System");
        user.setLastName("Administrator");
        user.setStatus(UserStatus.ACTIVE);
        user.setPasswordChangedAt(Instant.now());
        user.setMustChangePassword(true);
        user.setRoles(new HashSet<>(Set.of(superAdminRole)));
        user = userRepository.save(user);

        auditService.audit(user.getId(), user.getEmail(), "AUTH_SUPER_ADMIN_BOOTSTRAP", "USER", user.getId().toString(),
                Map.of("bootstrap", true), null);
        log.warn("SUPER_ADMIN bootstrap created account for configured email; password change required on first use");
    }

    private String normalize(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
