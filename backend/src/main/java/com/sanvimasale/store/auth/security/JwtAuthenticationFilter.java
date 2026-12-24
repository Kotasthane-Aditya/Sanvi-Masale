package com.sanvimasale.store.auth.security;

import com.sanvimasale.store.auth.entity.User;
import com.sanvimasale.store.auth.entity.UserStatus;
import com.sanvimasale.store.auth.repository.UserRepository;
import com.sanvimasale.store.auth.service.AccessTokenRevocationService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserRepository userRepository;
    private final AccessTokenRevocationService revocationService;

    public JwtAuthenticationFilter(JwtService jwtService, UserRepository userRepository,
                                   AccessTokenRevocationService revocationService) {
        this.jwtService = jwtService;
        this.userRepository = userRepository;
        this.revocationService = revocationService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith("Bearer ")) {
            filterChain.doFilter(request, response);
            return;
        }

        String token = header.substring(7).trim();
        if (token.isEmpty()) {
            filterChain.doFilter(request, response);
            return;
        }

        try {
            Claims claims = jwtService.parseAccessToken(token);
            UUID userId = UUID.fromString(claims.getSubject());
            String jti = claims.getId();
            Integer version = claims.get("ver", Integer.class);
            if (jti == null || version == null) {
                filterChain.doFilter(request, response);
                return;
            }
            if (revocationService.isRevoked(jti)) {
                filterChain.doFilter(request, response);
                return;
            }
            User user = userRepository.findById(userId).orElse(null);
            if (user == null || user.getDeletedAt() != null || user.getStatus() == UserStatus.DISABLED) {
                filterChain.doFilter(request, response);
                return;
            }
            if (user.isLocked(Instant.now()) || user.getTokenVersion() != version) {
                filterChain.doFilter(request, response);
                return;
            }
            if (user.isMustChangePassword() && !isPasswordChangeAllowedPath(request.getServletPath())) {
                SecurityContextHolder.clearContext();
                filterChain.doFilter(request, response);
                return;
            }

            List<SimpleGrantedAuthority> authorities = new ArrayList<>();
            user.getRoles().forEach(role -> {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + role.getCode()));
                role.getPermissions().forEach(p -> authorities.add(new SimpleGrantedAuthority(p.getCode())));
            });

            AuthUserPrincipal principal = AuthUserPrincipal.from(user, jti, claims.getExpiration().toInstant());
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(principal, null, authorities);
            SecurityContextHolder.getContext().setAuthentication(authentication);
        } catch (JwtException | IllegalArgumentException ignored) {
            SecurityContextHolder.clearContext();
        }

        filterChain.doFilter(request, response);
    }

    private boolean isPasswordChangeAllowedPath(String path) {
        return "/api/v1/auth/change-password".equals(path)
                || "/api/v1/auth/me".equals(path)
                || "/api/v1/auth/logout".equals(path);
    }
}
