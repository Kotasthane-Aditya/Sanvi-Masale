package com.sanvimasale.store.config;

import com.sanvimasale.store.auth.security.JwtAuthenticationFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.security.web.header.writers.DelegatingRequestMatcherHeaderWriter;
import org.springframework.security.web.header.writers.StaticHeadersWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private static final String API_CONTENT_POLICY =
            "default-src 'none'; frame-ancestors 'none'; base-uri 'none'; form-action 'none'";
    private static final String PAGE_CONTENT_POLICY =
            "default-src 'self'; script-src 'self' 'unsafe-inline'; style-src 'self' 'unsafe-inline'; "
                    + "img-src 'self' data: blob: https:; object-src 'none'; frame-ancestors 'none'; "
                    + "base-uri 'self'; form-action 'self'";

    private static boolean isApi(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api/") || path.startsWith("/actuator");
    }

    /** Reading anything outside the API: the portal pages and their files, which hold no private data. */
    private static boolean isPortalFile(HttpServletRequest request) {
        return ("GET".equals(request.getMethod()) || "HEAD".equals(request.getMethod())) && !isApi(request);
    }

    /** True when a browser is calling from a page this same server handed out. */
    private static boolean isOwnPage(String origin, String host) {
        return origin != null && host != null
                && (origin.equalsIgnoreCase("https://" + host) || origin.equalsIgnoreCase("http://" + host));
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationFilter jwtAuthenticationFilter) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable) // Stateless JWT for API auth; cookie-based refresh uses double-submit CSRF token checked in controller.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/health",
                                "/api/v1/health/**",
                                "/swagger-ui.html",
                                "/swagger-ui/**",
                                "/v3/api-docs",
                                "/v3/api-docs/**",
                                "/actuator/health",
                                "/error"
                        ).permitAll()
                        .requestMatchers(SecurityConfig::isPortalFile).permitAll()
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register",
                                "/api/v1/auth/login",
                                "/api/v1/auth/refresh",
                                "/api/v1/auth/logout"
                        ).permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/catalog/**", "/media/**").permitAll()
                        .requestMatchers("/api/v1/admin/catalog/**").hasAnyRole("SUPER_ADMIN", "ADMIN_OPS") // coarse outer boundary; endpoint-specific @PreAuthorize required
                        .requestMatchers("/api/v1/admin/**").hasAnyRole("SUPER_ADMIN", "ADMIN_OPS", "MANUFACTURING_MANAGER", "SUPPORT_AGENT") // coarse outer boundary; endpoint-specific @PreAuthorize required
                        .requestMatchers("/api/v1/warehouse/**").hasAnyRole("SUPER_ADMIN", "WAREHOUSE_MANAGER", "WAREHOUSE_ASSOCIATE") // coarse outer boundary; endpoint-specific @PreAuthorize required
                        .requestMatchers("/api/v1/auth/**").authenticated()
                        .anyRequest().authenticated())
                .cors(Customizer.withDefaults())
                .headers(headers -> {
                    headers.frameOptions(frame -> frame.deny());
                    headers.contentTypeOptions(Customizer.withDefaults());
                    headers.referrerPolicy(r -> r.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN));
                    headers.permissionsPolicyHeader(p -> p.policy("camera=(), microphone=(), geolocation=(), payment=()"));
                    // The API returns data only; the portal pages have to run their own scripts.
                    headers.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                            SecurityConfig::isApi, new StaticHeadersWriter("Content-Security-Policy", API_CONTENT_POLICY)));
                    headers.addHeaderWriter(new DelegatingRequestMatcherHeaderWriter(
                            request -> !isApi(request), new StaticHeadersWriter("Content-Security-Policy", PAGE_CONTENT_POLICY)));
                })
                .addFilterBefore(jwtAuthenticationFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        // Argon2id defaults: saltLength=16, hashLength=32, parallelism=1, memory=16384, iterations=2
        return Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
    }

    @Bean
    CorsConfigurationSource corsConfigurationSource(AppProperties appProperties) {
        CorsConfiguration configuration = new CorsConfiguration();
        configuration.setAllowedOrigins(appProperties.cors().allowedOrigins());
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        configuration.setAllowedHeaders(List.of("Authorization", "Content-Type", "Accept", "X-Requested-With", "X-CSRF-Token", "Idempotency-Key"));
        configuration.setExposedHeaders(List.of("Location"));
        configuration.setAllowCredentials(true); // required for HttpOnly refresh-token cookies across configured portal origins
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", configuration);
        // Behind a host's HTTPS proxy the server sees plain HTTP, so it would treat its own pages as
        // another site. Allow them by matching the address the browser asked for.
        return request -> {
            CorsConfiguration allowed = source.getCorsConfiguration(request);
            String origin = request.getHeader("Origin");
            if (allowed == null || !isOwnPage(origin, request.getHeader("Host"))) {
                return allowed;
            }
            CorsConfiguration own = new CorsConfiguration(allowed);
            own.setAllowedOrigins(List.of(origin));
            return own;
        };
    }
}
