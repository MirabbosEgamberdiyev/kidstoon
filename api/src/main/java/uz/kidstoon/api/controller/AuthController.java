package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.AuthExpressions;
import uz.kidstoon.api.service.AuthService;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.util.Map;
import java.util.UUID;

@Tag(name = "Authentication", description = "Multi-tenant user authentication, MFA, and session lifecycle")
@RestController
@RequestMapping("/api/v1/auth")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "Sign up as a new user & create tenant", description = "Registers user, provisions personal tenant, and issues tokens")
    @PostMapping("/signup")
    public ResponseEntity<LoginResponse> signUp(@Valid @RequestBody SignUpRequest request, HttpServletRequest servletRequest) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        return ResponseEntity.status(HttpStatus.CREATED).body(authService.signUp(request, ip, userAgent));
    }

    @Operation(summary = "Login to KidsToon Studio", description = "Authenticates user using email and Argon2id password hash")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(@Valid @RequestBody LoginRequest request, HttpServletRequest servletRequest) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        return ResponseEntity.ok(authService.login(request, ip, userAgent));
    }

    @Operation(summary = "Verify 2FA TOTP or Recovery Code", description = "Verifies second factor and exchanges MFA ticket for access & refresh tokens")
    @PostMapping("/mfa/verify")
    public ResponseEntity<LoginResponse> verifyMfa(@Valid @RequestBody MfaVerifyRequest request, HttpServletRequest servletRequest) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        return ResponseEntity.ok(authService.verifyMfa(request, ip, userAgent));
    }

    @Operation(summary = "Generate 2FA Setup Keys", description = "Generates new TOTP Base32 secret, QR code URI, and 10 recovery codes")
    @PostMapping("/mfa/setup")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<MfaSetupResponse> setupMfa() {
        UUID userId = TenantContextHolder.getContext().map(TenantContext::getUserId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user required"));
        return ResponseEntity.ok(authService.setupMfa(userId));
    }

    @Operation(summary = "Enable 2FA for Account", description = "Validates code and locks 2FA activation on account")
    @PostMapping("/mfa/enable")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<Map<String, String>> enableMfa(@Valid @RequestBody MfaEnableRequest request) {
        UUID userId = TenantContextHolder.getContext().map(TenantContext::getUserId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user required"));
        authService.enableMfa(userId, request);
        return ResponseEntity.ok(Map.of("message", "Two-factor authentication enabled successfully"));
    }

    @Operation(summary = "Rotate Refresh Token", description = "Exchanges rotating refresh token for a new access token with reuse detection")
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(@Valid @RequestBody RefreshTokenRequest request, HttpServletRequest servletRequest) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        return ResponseEntity.ok(authService.refreshToken(request, ip, userAgent));
    }

    @Operation(summary = "Logout single session", description = "Revokes current refresh token")
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(@RequestBody(required = false) RefreshTokenRequest request) {
        if (request != null && request.getRefreshToken() != null) {
            authService.logout(request.getRefreshToken());
        }
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @Operation(summary = "Logout all sessions everywhere", description = "Revokes all refresh tokens across all devices")
    @PostMapping("/logout-all")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<Map<String, String>> logoutAll() {
        UUID userId = TenantContextHolder.getContext().map(TenantContext::getUserId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user required"));
        authService.logoutAll(userId);
        return ResponseEntity.ok(Map.of("message", "All active sessions revoked"));
    }

    @Operation(summary = "Get Current User Profile & Tenants", description = "Returns profile and list of accessible tenant memberships")
    @GetMapping("/me")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<LoginResponse> getCurrentUser() {
        TenantContext ctx = TenantContextHolder.getContext()
                .orElseThrow(() -> new IllegalStateException("Authenticated context required"));
        return ResponseEntity.ok(authService.getCurrentUserProfile(ctx.getUserId(), ctx.getTenantId()));
    }
}
