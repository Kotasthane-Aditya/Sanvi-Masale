package com.sanvimasale.store.auth;

import com.sanvimasale.store.auth.entity.Role;
import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.repository.AuditLogRepository;
import com.sanvimasale.store.auth.repository.LoginActivityRepository;
import com.sanvimasale.store.auth.repository.RoleRepository;
import com.sanvimasale.store.auth.repository.UserRepository;
import com.sanvimasale.store.auth.security.ClientIpResolver;
import com.sanvimasale.store.auth.service.AuthAuditService;
import com.sanvimasale.store.auth.service.SuperAdminBootstrapService;
import com.sanvimasale.store.config.AuthProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class SuperAdminBootstrapServiceTest {

    private UserRepository userRepository;
    private RoleRepository roleRepository;
    private PasswordEncoder passwordEncoder;
    private AuthAuditService auditService;
    private AuditLogRepository auditLogRepository;
    private SuperAdminBootstrapService service;

    @BeforeEach
    void setUp() {
        userRepository = mock(UserRepository.class);
        roleRepository = mock(RoleRepository.class);
        passwordEncoder = mock(PasswordEncoder.class);
        auditLogRepository = mock(AuditLogRepository.class);
        LoginActivityRepository loginActivityRepository = mock(LoginActivityRepository.class);
        AuthProperties props = new AuthProperties("test-jwt-secret-for-local-tests-only-32-bytes-minimum", "iss", "aud", 900, 604800, 5, 15, 10, 30, false, List.of(), false, "Lax", "admin@example.com", "BootstrapPass123!");
        auditService = new AuthAuditService(loginActivityRepository, auditLogRepository, new ClientIpResolver(props));
        service = new SuperAdminBootstrapService(userRepository, roleRepository, passwordEncoder, props, auditService);
    }

    @Test
    void createsSuperAdminWhenNoneExistsAndAudits() {
        Role role = new Role(); role.setCode("SUPER_ADMIN"); role.setName("Super Admin");
        when(userRepository.findAll()).thenReturn(List.of());
        when(roleRepository.findByCode("SUPER_ADMIN")).thenReturn(Optional.of(role));
        when(passwordEncoder.encode("BootstrapPass123!")).thenReturn("encoded-hash");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> {
            User u = inv.getArgument(0);
            var f = User.class.getDeclaredField("id");
            f.setAccessible(true);
            f.set(u, UUID.randomUUID());
            assertThat(u.isMustChangePassword()).isTrue();
            assertThat(u.getPasswordHash()).isEqualTo("encoded-hash");
            assertThat(u.getRoles()).extracting(Role::getCode).containsExactly("SUPER_ADMIN");
            return u;
        });

        service.run(null);

        verify(userRepository).save(any(User.class));
        var captor = ArgumentCaptor.forClass(com.sanvimasale.store.auth.entity.AuditLog.class);
        verify(auditLogRepository).save(captor.capture());
        assertThat(captor.getValue().getAction()).isEqualTo("AUTH_SUPER_ADMIN_BOOTSTRAP");
        assertThat(captor.getValue().getDetails()).doesNotContainValue("BootstrapPass123!");
    }

    @Test
    void skipsWhenSuperAdminAlreadyExists() {
        User existing = new User();
        Role role = new Role(); role.setCode("SUPER_ADMIN");
        existing.setRoles(Set.of(role));
        when(userRepository.findAll()).thenReturn(List.of(existing));

        service.run(null);

        verify(userRepository, never()).save(any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    void refusesWhenEmailAlreadyExists() {
        User existing = new User();
        Role customer = new Role(); customer.setCode("CUSTOMER");
        existing.setRoles(Set.of(customer));
        when(userRepository.findAll()).thenReturn(List.of(existing));
        when(userRepository.existsByEmailIgnoreCase("admin@example.com")).thenReturn(true);

        assertThatThrownBy(() -> service.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("refusing to auto-promote");
        verify(userRepository, never()).save(any());
    }
}
