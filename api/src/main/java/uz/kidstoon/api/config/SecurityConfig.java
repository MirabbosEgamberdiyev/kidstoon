package uz.kidstoon.api.config;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.annotation.web.configurers.HeadersConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.header.writers.ReferrerPolicyHeaderWriter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import uz.kidstoon.api.security.ApiKeyAuthenticationFilter;
import uz.kidstoon.api.security.JwtAuthFilter;
import uz.kidstoon.api.security.RateLimitingFilter;
import uz.kidstoon.api.security.SseTicketAuthenticationFilter;

import java.util.Arrays;
import java.util.List;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthFilter jwtAuthFilter;
    private final ApiKeyAuthenticationFilter apiKeyAuthenticationFilter;
    private final SseTicketAuthenticationFilter sseTicketAuthenticationFilter;
    private final RateLimitingFilter rateLimitingFilter;
    private final uz.kidstoon.api.security.JwtTokenProvider jwtTokenProvider;

    @Value("${kidstoon.security.cors.allowed-origins:http://localhost:3000,http://localhost:3001,http://localhost:5173,http://localhost:80,https://app.kidstoon.uz,https://admin.kidstoon.uz}")
    private String allowedOrigins;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // OWASP ASVS Level 2 Security Headers
                .headers(headers -> {
                    headers.contentSecurityPolicy(csp -> csp
                            .policyDirectives("default-src 'self'; script-src 'self'; style-src 'self' 'unsafe-inline'; img-src 'self' data: https:; font-src 'self' data:; connect-src 'self' https:; frame-ancestors 'none'; object-src 'none'; base-uri 'self';")
                    );
                    headers.frameOptions(HeadersConfigurer.FrameOptionsConfig::deny);
                    headers.xssProtection(xss -> xss.disable());
                    headers.contentTypeOptions(Customizer.withDefaults());
                    headers.referrerPolicy(referrer -> referrer.policy(ReferrerPolicyHeaderWriter.ReferrerPolicy.STRICT_ORIGIN_WHEN_CROSS_ORIGIN));
                    headers.permissionsPolicy(permissions -> permissions.policy("camera=(), microphone=(), geolocation=(), payment=()"));
                    headers.httpStrictTransportSecurity(hsts -> hsts
                            .includeSubDomains(true)
                            .maxAgeInSeconds(31536000)
                            .preload(true)
                    );
                })
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/v1/auth/**",
                                "/api/v1/staff/auth/**",
                                "/api/v1/billing/plans",
                                "/api/v1/billing/quote",
                                "/api/v1/payments/payme",
                                "/api/v1/payments/click/prepare",
                                "/api/v1/payments/click/complete",
                                "/api/v1/payments/stripe/webhook",
                                "/api/v1/public/**",
                                "/api/v1/youtube/oauth/callback",
                                "/actuator/health",
                                "/actuator/health/liveness",
                                "/actuator/health/readiness"
                        ).permitAll()
                        .requestMatchers(
                                "/actuator/**",
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html"
                        ).hasRole("STAFF")
                        .requestMatchers("/api/v1/staff/**").hasRole("STAFF")
                        .anyRequest().authenticated()
                )
                // Unauthenticated requests must yield 401 (not Spring's default 403) so clients can refresh tokens.
                .exceptionHandling(ex -> ex.authenticationEntryPoint((request, response, authException) -> {
                    // A valid token that lacks the required role (e.g. tenant token on /staff/**) is 403, not 401.
                    String authz = request.getHeader("Authorization");
                    boolean validToken = authz != null && authz.startsWith("Bearer ") && jwtTokenProvider.validateToken(authz.substring(7));
                    response.setStatus(validToken ? jakarta.servlet.http.HttpServletResponse.SC_FORBIDDEN : jakarta.servlet.http.HttpServletResponse.SC_UNAUTHORIZED);
                    response.setContentType("application/problem+json");
                    response.setCharacterEncoding("UTF-8");
                    response.setHeader("WWW-Authenticate", "Bearer");
                    response.getWriter().write("{\"type\":\"https://kidstoon.uz/errors/" + (validToken ? "forbidden" : "unauthorized")
                            + "\",\"title\":\"" + (validToken ? "FORBIDDEN" : "UNAUTHORIZED")
                            + "\",\"status\":" + (validToken ? 403 : 401)
                            + ",\"errorCode\":\"" + (validToken ? "AUTH_403" : "AUTH_401") + "\",\"instance\":\""
                            + request.getRequestURI().replace("\"", "") + "\"}");
                }))
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(apiKeyAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(sseTicketAuthenticationFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(rateLimitingFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    @Bean
    public uz.kidstoon.common.security.EnvelopeEncryptionService envelopeEncryptionService(
            uz.kidstoon.api.security.JwtProperties jwtProperties
    ) {
        var service = new uz.kidstoon.common.security.AesGcmEnvelopeEncryptionService(
                jwtProperties.tokenEncryptionKeyId(),
                jwtProperties.tokenEncryptionKey()
        );
        if (jwtProperties.previousTokenEncryptionKeys() != null && !jwtProperties.previousTokenEncryptionKeys().isBlank()) {
            for (String pair : jwtProperties.previousTokenEncryptionKeys().split(",")) {
                String[] parts = pair.split(":");
                if (parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
                    byte[] rawKey = decodeHexOrBase64(parts[1].trim());
                    service.registerKey(parts[0].trim(), new javax.crypto.spec.SecretKeySpec(rawKey, "AES"));
                }
            }
        }
        return service;
    }

    private byte[] decodeHexOrBase64(String key) {
        if (key.matches("^[0-9a-fA-F]{64}$")) {
            return java.util.HexFormat.of().parseHex(key);
        }
        return java.util.Base64.getDecoder().decode(key);
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // OWASP Password Storage Cheat Sheet minimum for Argon2id: m=19 MiB (19456 KiB), t=2, p=1
        return new Argon2PasswordEncoder(16, 32, 1, 19456, 2);
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authConfig) throws Exception {
        return authConfig.getAuthenticationManager();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration configuration = new CorsConfiguration();
        List<String> origins = Arrays.stream(allowedOrigins.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .toList();
        configuration.setAllowedOrigins(origins);
        configuration.setAllowedMethods(List.of("GET", "POST", "PUT", "DELETE", "OPTIONS", "PATCH"));
        configuration.setAllowedHeaders(List.of(
                "Authorization", "Content-Type", "X-Tenant-Id", "X-Audit-Reason",
                "X-API-Key", "X-Device-Fingerprint", "Accept", "Origin"
        ));
        configuration.setAllowCredentials(true);
        configuration.setMaxAge(3600L);

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", configuration);
        return source;
    }
}
