package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.AuthCookieHelper;
import uz.kidstoon.api.security.AuthExpressions;
import uz.kidstoon.api.security.CsrfOriginValidator;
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
    private final AuthCookieHelper cookieHelper;
    private final CsrfOriginValidator csrfOriginValidator;

    @Operation(summary = "Sign up as a new user & create tenant", description = "Registers user, provisions personal tenant, and issues tokens")
    @PostMapping("/signup")
    public ResponseEntity<LoginResponse> signUp(
            @Valid @RequestBody SignUpRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        LoginResponse response = authService.signUp(request, ip, userAgent);
        attachRefreshCookieAndSanitize(response, servletResponse);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @Operation(summary = "Login to KidsToon Studio", description = "Authenticates user using email and Argon2id password hash")
    @PostMapping("/login")
    public ResponseEntity<LoginResponse> login(
            @Valid @RequestBody LoginRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        LoginResponse response = authService.login(request, ip, userAgent);
        attachRefreshCookieAndSanitize(response, servletResponse);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Verify 2FA TOTP or Recovery Code", description = "Verifies second factor and exchanges MFA ticket for access & refresh tokens")
    @PostMapping("/mfa/verify")
    public ResponseEntity<LoginResponse> verifyMfa(
            @Valid @RequestBody MfaVerifyRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        LoginResponse response = authService.verifyMfa(request, ip, userAgent);
        attachRefreshCookieAndSanitize(response, servletResponse);
        return ResponseEntity.ok(response);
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

    @Operation(summary = "Rotate Refresh Token", description = "Exchanges rotating refresh cookie for a new access token with reuse detection")
    @PostMapping("/refresh")
    public ResponseEntity<LoginResponse> refresh(
            @CookieValue(name = AuthCookieHelper.USER_REFRESH_COOKIE, required = false) String cookieRefreshToken,
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        boolean hasCookie = cookieRefreshToken != null && !cookieRefreshToken.isBlank();
        csrfOriginValidator.validateOriginForCookie(servletRequest, hasCookie);

        String effectiveToken = hasCookie
                ? cookieRefreshToken
                : (request != null ? request.getRefreshToken() : null);

        String ip = servletRequest.getRemoteAddr();
        String userAgent = servletRequest.getHeader("User-Agent");
        LoginResponse response = authService.refreshToken(new RefreshTokenRequest(effectiveToken), ip, userAgent);
        attachRefreshCookieAndSanitize(response, servletResponse);
        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Logout single session", description = "Revokes current refresh token and clears refresh cookie")
    @PostMapping("/logout")
    public ResponseEntity<Map<String, String>> logout(
            @CookieValue(name = AuthCookieHelper.USER_REFRESH_COOKIE, required = false) String cookieRefreshToken,
            @RequestBody(required = false) RefreshTokenRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        boolean hasCookie = cookieRefreshToken != null && !cookieRefreshToken.isBlank();
        csrfOriginValidator.validateOriginForCookie(servletRequest, hasCookie);

        String effectiveToken = hasCookie
                ? cookieRefreshToken
                : (request != null ? request.getRefreshToken() : null);
        if (effectiveToken != null && !effectiveToken.isBlank()) {
            authService.logout(effectiveToken);
        }
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.clearUserRefreshCookie().toString());
        return ResponseEntity.ok(Map.of("message", "Logged out successfully"));
    }

    @Operation(summary = "Logout all sessions everywhere", description = "Revokes all refresh tokens across all devices")
    @PostMapping("/logout-all")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<Map<String, String>> logoutAll(HttpServletResponse servletResponse) {
        UUID userId = TenantContextHolder.getContext().map(TenantContext::getUserId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user required"));
        authService.logoutAll(userId);
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.clearUserRefreshCookie().toString());
        return ResponseEntity.ok(Map.of("message", "All active sessions revoked"));
    }

    private static final Map<String, String> ACCEPTED = Map.of("message", "accepted");

    @Operation(summary = "Request a password reset email",
            description = "Always returns the same 200 response whether or not the email is registered (anti-enumeration)")
    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, String>> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        authService.forgotPassword(request.getEmail());
        return ResponseEntity.ok(ACCEPTED);
    }

    @Operation(summary = "Reset password with an emailed single-use token",
            description = "Sets a new password, resets lockout counters and revokes every refresh token of the user")
    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, String>> resetPassword(
            @Valid @RequestBody ResetPasswordRequest request,
            HttpServletResponse servletResponse
    ) {
        authService.resetPassword(request);
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.clearUserRefreshCookie().toString());
        return ResponseEntity.ok(Map.of("message", "Password updated"));
    }

    @Operation(summary = "Confirm email address with an emailed single-use token")
    @PostMapping("/verify-email")
    public ResponseEntity<Map<String, String>> verifyEmail(@Valid @RequestBody VerifyEmailRequest request) {
        authService.verifyEmail(request.getToken());
        return ResponseEntity.ok(Map.of("message", "Email verified"));
    }

    @Operation(summary = "Resend the email verification message", description = "Requires authentication")
    @PostMapping("/verify-email/resend")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<Map<String, String>> resendVerification() {
        UUID userId = TenantContextHolder.getContext().map(TenantContext::getUserId)
                .orElseThrow(() -> new IllegalStateException("Authenticated user required"));
        authService.resendVerification(userId);
        return ResponseEntity.ok(ACCEPTED);
    }

    private void attachRefreshCookieAndSanitize(LoginResponse response, HttpServletResponse servletResponse) {
        if (response != null && response.getRefreshToken() != null && !response.getRefreshToken().isBlank()) {
            servletResponse.addHeader(
                    HttpHeaders.SET_COOKIE,
                    cookieHelper.userRefreshCookie(response.getRefreshToken()).toString()
            );
            response.setRefreshToken(null);
        }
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
