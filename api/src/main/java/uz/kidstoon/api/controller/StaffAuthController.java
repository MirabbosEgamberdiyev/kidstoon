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
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.AuthCookieHelper;
import uz.kidstoon.api.security.CsrfOriginValidator;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "Staff Authentication & User Management", description = "Admin-UI staff operator authentication with mandatory MFA and staff role management")
@RestController
@RequestMapping("/api/v1/staff")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class StaffAuthController {

    private final StaffService staffService;
    private final AuthCookieHelper cookieHelper;
    private final CsrfOriginValidator csrfOriginValidator;

    @Operation(summary = "Staff Login Step 1", description = "Verifies email and password, returning 2FA challenge ticket")
    @PostMapping("/auth/login")
    public ResponseEntity<StaffLoginResponse> login(@Valid @RequestBody StaffLoginRequest request) {
        return ResponseEntity.ok(staffService.login(request));
    }

    @Operation(summary = "Staff Login Step 2 (MFA)", description = "Verifies TOTP 2FA code and issues staff JWT + HttpOnly refresh cookie")
    @PostMapping("/auth/mfa")
    public ResponseEntity<StaffLoginResponse> verifyMfa(
            @Valid @RequestBody StaffMfaRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        StaffLoginResponse res = staffService.verifyStaffMfa(request);
        String rawRefresh = staffService.issueStaffSessionRefreshToken(
                res.getStaffId(), servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"));
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.staffRefreshCookie(rawRefresh).toString());
        return ResponseEntity.ok(res);
    }

    @Operation(summary = "Staff First-Login Enrollment Setup", description = "Returns TOTP QR/secret bound to server-side encrypted pending state")
    @PostMapping("/auth/enroll/setup")
    public ResponseEntity<StaffEnrollSetupResponse> setupEnrollment(@Valid @RequestBody StaffEnrollSetupRequest request) {
        return ResponseEntity.ok(staffService.setupStaffEnrollment(request));
    }

    @Operation(summary = "Staff First-Login Enrollment Completion", description = "Completes mandatory password rotation and TOTP activation")
    @PostMapping("/auth/enroll/complete")
    public ResponseEntity<StaffLoginResponse> completeEnrollment(
            @Valid @RequestBody StaffEnrollCompleteRequest request,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        StaffLoginResponse res = staffService.completeStaffEnrollment(request);
        String rawRefresh = staffService.issueStaffSessionRefreshToken(
                res.getStaffId(), servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"));
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.staffRefreshCookie(rawRefresh).toString());
        return ResponseEntity.ok(res);
    }

    @Operation(summary = "Get current staff profile", description = "Returns active staff operator profile and permissions")
    @GetMapping("/auth/me")
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<StaffUserDto> getCurrentStaff() {
        UUID staffId = TenantContextHolder.getContext()
                .map(TenantContext::getStaffId)
                .or(() -> TenantContextHolder.getContext().map(TenantContext::getUserId))
                .orElseThrow(() -> new IllegalStateException("Staff context required"));

        return ResponseEntity.ok(staffService.getStaffProfile(staffId));
    }

    @Operation(summary = "Refresh staff access token", description = "Rotates HttpOnly staff refresh cookie (with 8h absolute cap) and issues fresh staff JWT")
    @PostMapping("/auth/refresh")
    public ResponseEntity<StaffLoginResponse> refreshStaffToken(
            @CookieValue(name = AuthCookieHelper.STAFF_REFRESH_COOKIE, required = false) String cookieRefreshToken,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        boolean hasCookie = cookieRefreshToken != null && !cookieRefreshToken.isBlank();
        csrfOriginValidator.validateOriginForCookie(servletRequest, hasCookie);

        if (hasCookie) {
            var session = staffService.refreshWithCookie(
                    cookieRefreshToken, servletRequest.getRemoteAddr(), servletRequest.getHeader("User-Agent"));
            servletResponse.addHeader(
                    HttpHeaders.SET_COOKIE, cookieHelper.staffRefreshCookie(session.refreshToken()).toString());
            return ResponseEntity.ok(session.response());
        }

        UUID staffId = TenantContextHolder.getContext()
                .map(TenantContext::getStaffId)
                .or(() -> TenantContextHolder.getContext().map(TenantContext::getUserId))
                .orElseThrow(() -> new uz.kidstoon.common.error.KidsToonException(
                        uz.kidstoon.common.error.ErrorCode.UNAUTHORIZED, "Staff session required"));

        return ResponseEntity.ok(staffService.refreshStaffToken(staffId));
    }

    @Operation(summary = "Logout staff session", description = "Revokes staff refresh token and clears HttpOnly cookie")
    @PostMapping("/auth/logout")
    public ResponseEntity<Map<String, String>> logout(
            @CookieValue(name = AuthCookieHelper.STAFF_REFRESH_COOKIE, required = false) String cookieRefreshToken,
            HttpServletRequest servletRequest,
            HttpServletResponse servletResponse
    ) {
        boolean hasCookie = cookieRefreshToken != null && !cookieRefreshToken.isBlank();
        csrfOriginValidator.validateOriginForCookie(servletRequest, hasCookie);
        if (hasCookie) {
            staffService.revokeStaffSessionCookie(cookieRefreshToken);
        }
        servletResponse.addHeader(HttpHeaders.SET_COOKIE, cookieHelper.clearStaffRefreshCookie().toString());
        return ResponseEntity.ok(Map.of("message", "Staff logged out successfully"));
    }

    // --- Staff Operators Management ---

    @Operation(summary = "List all staff operators", description = "Returns all backoffice staff users")
    @GetMapping("/users")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<List<StaffUserDto>> listStaffUsers() {
        return ResponseEntity.ok(staffService.listAllStaffUsers());
    }

    @Operation(summary = "Create/Invite a new staff operator", description = "Creates a new staff operator with role")
    @PostMapping("/users")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<StaffUserDto> createStaffUser(@Valid @RequestBody CreateStaffUserRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(staffService.createStaffUser(request));
    }

    @Operation(summary = "Update staff role", description = "Updates role for a staff user")
    @PutMapping("/users/{staffId}/role")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<StaffUserDto> updateStaffRole(
            @PathVariable UUID staffId,
            @Valid @RequestBody UpdateStaffRoleRequest request
    ) {
        return ResponseEntity.ok(staffService.updateStaffRole(staffId, request.getRole()));
    }

    @Operation(summary = "Update staff status", description = "Suspends or activates staff user")
    @PutMapping("/users/{staffId}/status")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<StaffUserDto> updateStaffStatus(
            @PathVariable UUID staffId,
            @Valid @RequestBody UpdateStaffStatusRequest request
    ) {
        return ResponseEntity.ok(staffService.updateStaffStatus(staffId, request.getStatus()));
    }
}
