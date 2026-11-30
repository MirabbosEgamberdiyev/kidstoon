package uz.kidstoon.api.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.api.security.MfaAttemptService;
import uz.kidstoon.api.security.StaffRefreshTokenService;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.enums.*;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.security.EnvelopeEncryptionService;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.repository.*;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class StaffService {

    private final StaffUserRepository staffUserRepository;
    private final StaffAuditLogRepository staffAuditLogRepository;
    private final TenantRepository tenantRepository;
    private final CreditAccountRepository creditAccountRepository;
    private final VideoJobRepository videoJobRepository;
    private final MembershipRepository membershipRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider tokenProvider;
    private final TotpService totpService;
    private final EnvelopeEncryptionService encryptionService;
    private final MfaAttemptService mfaAttemptService;
    private final LoginAttemptService loginAttemptService;
    private final StaffRefreshTokenService staffRefreshTokenService;
    private volatile String dummyPasswordHash;

    /** Mandatory TOTP for staff. May be disabled ONLY in local/test profiles (enforced by StartupSecretsValidator). */
    @org.springframework.beans.factory.annotation.Value("${kidstoon.security.staff-mfa-required:true}")
    private boolean staffMfaRequired;

    @Transactional
    public StaffLoginResponse login(StaffLoginRequest request) {
        Optional<StaffUser> staffOpt = staffUserRepository.findByEmailIgnoreCase(request.getEmail());
        if (staffOpt.isEmpty()) {
            passwordEncoder.matches(request.getPassword(), getOrCreateDummyHash());
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid staff credentials");
        }
        StaffUser staff = staffOpt.get();

        if (staff.getStatus() != StaffUserStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is disabled or suspended");
        }

        if (staff.getLockedUntil() != null && staff.getLockedUntil().isAfter(Instant.now())) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                    "Staff account is temporarily locked due to multiple failed attempts.");
        }

        if (!passwordEncoder.matches(request.getPassword(), staff.getPasswordHash())) {
            loginAttemptService.recordFailedStaffLogin(staff.getId());
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid staff credentials");
        }

        staff.setFailedLoginAttempts(0);
        staff.setLockedUntil(null);
        if (passwordEncoder.upgradeEncoding(staff.getPasswordHash())) {
            staff.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        }

        if (!staffMfaRequired) {
            // Local/dev convenience: password-only staff sign-in (never enabled in production profiles).
            staff.setLastLoginAt(Instant.now());
            staffUserRepository.save(staff);
            return buildAuthenticatedStaffResponse(staff, tokenProvider.generateStaffToken(staff));
        }

        boolean missingMfa = staff.getMfaSecret() == null || staff.getMfaSecret().isBlank();
        if (staff.isMustChangePassword() || missingMfa) {
            if (staff.getPendingMfaSecret() == null || staff.getPendingMfaSecret().isBlank()) {
                staff.setPendingMfaSecret(encryptionService.encrypt(totpService.generateSecret()));
            }
            staffUserRepository.save(staff);
            String enrollToken = tokenProvider.generateStaffEnrollmentToken(
                    staff.getId(), UUID.randomUUID().toString(), staff.isMustChangePassword(), missingMfa);
            return StaffLoginResponse.builder()
                    .step("ENROLLMENT_REQUIRED")
                    .staffId(staff.getId())
                    .email(staff.getEmail())
                    .displayName(staff.getDisplayName())
                    .role(staff.getRole())
                    .staff(toStaffUserDto(staff))
                    .mfaRequired(true)
                    .enrollmentRequired(true)
                    .mustChangePassword(staff.isMustChangePassword())
                    .mfaToken(enrollToken)
                    .build();
        }

        staffUserRepository.save(staff);

        // Staff login requires mandatory MFA
        String mfaToken = generateStaffMfaToken(staff.getId());
        return StaffLoginResponse.builder()
                .step("MFA_REQUIRED")
                .staffId(staff.getId())
                .email(staff.getEmail())
                .displayName(staff.getDisplayName())
                .role(staff.getRole())
                .staff(toStaffUserDto(staff))
                .mfaRequired(true)
                .enrollmentRequired(false)
                .mustChangePassword(false)
                .mfaToken(mfaToken)
                .build();
    }

    @Transactional
    public StaffLoginResponse verifyStaffMfa(StaffMfaRequest request) {
        var claims = tokenProvider.parseAndVerifyType(request.getMfaToken(), JwtTokenProvider.TYP_MFA);
        if (!"STAFF".equals(claims.get("realm", String.class))) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid staff MFA ticket realm");
        }
        String jti = claims.getId();
        UUID staffId = UUID.fromString(claims.getSubject());
        Instant ticketExp = claims.getExpiration() != null ? claims.getExpiration().toInstant() : Instant.now().plusSeconds(300);

        mfaAttemptService.ensureTicketUsable(jti, ticketExp);

        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));

        if (staff.getStatus() != StaffUserStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is disabled or suspended");
        }
        if (staff.isMustChangePassword() || staff.getMfaSecret() == null || staff.getMfaSecret().isBlank()) {
            mfaAttemptService.recordFailedAttempt(jti, staffId, "STAFF", ticketExp);
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff enrollment must be completed before sign-in");
        }

        String rawSecret = encryptionService.decrypt(staff.getMfaSecret());
        var step = totpService.verifyCodeAndGetStep(rawSecret, request.getCode(), staff.getMfaLastUsedStep());
        if (step.isEmpty()) {
            mfaAttemptService.recordFailedAttempt(jti, staffId, "STAFF", ticketExp);
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid 2FA code");
        }

        staff.setMfaLastUsedStep(step.getAsLong());
        staff.setLastLoginAt(Instant.now());
        staffUserRepository.save(staff);
        mfaAttemptService.consumeTicket(jti, staffId, "STAFF", ticketExp);

        String token = tokenProvider.generateStaffToken(staff);
        return buildAuthenticatedStaffResponse(staff, token);
    }

    @Transactional
    public StaffEnrollSetupResponse setupStaffEnrollment(StaffEnrollSetupRequest request) {
        var claims = parseStaffEnrollmentClaims(request.getMfaToken());
        String jti = claims.getId();
        UUID staffId = UUID.fromString(claims.getSubject());
        Instant ticketExp = claims.getExpiration() != null ? claims.getExpiration().toInstant() : Instant.now().plusSeconds(600);
        mfaAttemptService.ensureTicketUsable(jti, ticketExp);

        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));
        if (staff.getStatus() != StaffUserStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is disabled or suspended");
        }

        if (staff.getPendingMfaSecret() == null || staff.getPendingMfaSecret().isBlank()) {
            staff.setPendingMfaSecret(encryptionService.encrypt(totpService.generateSecret()));
            staffUserRepository.save(staff);
        }
        String rawSecret = encryptionService.decrypt(staff.getPendingMfaSecret());
        return StaffEnrollSetupResponse.builder()
                .secret(rawSecret)
                .qrCodeUri(totpService.getQrCodeUri(rawSecret, staff.getEmail()))
                .mustChangePassword(staff.isMustChangePassword())
                .build();
    }

    @Transactional
    public StaffLoginResponse completeStaffEnrollment(StaffEnrollCompleteRequest request) {
        var claims = parseStaffEnrollmentClaims(request.getMfaToken());
        String jti = claims.getId();
        UUID staffId = UUID.fromString(claims.getSubject());
        Instant ticketExp = claims.getExpiration() != null ? claims.getExpiration().toInstant() : Instant.now().plusSeconds(600);
        mfaAttemptService.ensureTicketUsable(jti, ticketExp);

        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));
        if (staff.getStatus() != StaffUserStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is disabled or suspended");
        }

        if (staff.isMustChangePassword()) {
            String newPwd = request.getNewPassword();
            if (newPwd == null || newPwd.length() < 16) {
                throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "New staff password must be at least 16 characters");
            }
            if (passwordEncoder.matches(newPwd, staff.getPasswordHash())) {
                throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "New password must differ from temporary password");
            }
        }

        String encryptedSecret = staff.getPendingMfaSecret() != null && !staff.getPendingMfaSecret().isBlank()
                ? staff.getPendingMfaSecret()
                : staff.getMfaSecret();
        if (encryptedSecret == null || encryptedSecret.isBlank()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Staff MFA enrollment secret is missing");
        }

        String rawSecret = encryptionService.decrypt(encryptedSecret);
        var step = totpService.verifyCodeAndGetStep(rawSecret, request.getCode(), staff.getMfaLastUsedStep());
        if (step.isEmpty()) {
            mfaAttemptService.recordFailedAttempt(jti, staffId, "STAFF_ENROLL", ticketExp);
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid 2FA verification code");
        }

        if (request.getNewPassword() != null && !request.getNewPassword().isBlank()) {
            staff.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
        }
        staff.setMustChangePassword(false);
        staff.setMfaSecret(encryptedSecret);
        staff.setPendingMfaSecret(null);
        staff.setMfaEnabled(true);
        staff.setMfaLastUsedStep(step.getAsLong());
        staff.setLastLoginAt(Instant.now());
        staffUserRepository.save(staff);
        mfaAttemptService.consumeTicket(jti, staffId, "STAFF_ENROLL", ticketExp);

        String token = tokenProvider.generateStaffToken(staff);
        return buildAuthenticatedStaffResponse(staff, token);
    }

    @Transactional(readOnly = true)
    public StaffUserDto getStaffProfile(UUID staffId) {
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));
        return toStaffUserDto(staff);
    }

    @Transactional
    public StaffLoginResponse refreshStaffToken(UUID staffId) {
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));

        if (staff.getStatus() != StaffUserStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is suspended");
        }

        String token = tokenProvider.generateStaffToken(staff);
        return buildAuthenticatedStaffResponse(staff, token);
    }

    @Transactional
    public String issueStaffSessionRefreshToken(UUID staffId, String ip, String userAgent) {
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));
        return staffRefreshTokenService.createStaffRefreshToken(staff, ip, userAgent);
    }

    @Transactional
    public StaffRefreshSession refreshWithCookie(String rawRefreshToken, String ip, String userAgent) {
        var rotated = staffRefreshTokenService.rotateStaffRefreshToken(rawRefreshToken, ip, userAgent);
        StaffUser staff = rotated.staff();
        String accessToken = tokenProvider.generateStaffToken(staff);
        return new StaffRefreshSession(buildAuthenticatedStaffResponse(staff, accessToken), rotated.rawToken());
    }

    @Transactional
    public void revokeStaffSessionCookie(String rawRefreshToken) {
        staffRefreshTokenService.revokeStaffToken(rawRefreshToken);
    }

    private StaffLoginResponse buildAuthenticatedStaffResponse(StaffUser staff, String token) {
        return StaffLoginResponse.builder()
                .step("AUTHENTICATED")
                .accessToken(token)
                .token(token)
                .staffId(staff.getId())
                .email(staff.getEmail())
                .displayName(staff.getDisplayName())
                .role(staff.getRole())
                .staff(toStaffUserDto(staff))
                .mfaRequired(false)
                .enrollmentRequired(false)
                .mustChangePassword(false)
                .build();
    }

    public record StaffRefreshSession(StaffLoginResponse response, String refreshToken) {
    }

    @Transactional(readOnly = true)
    public List<StaffUserDto> listAllStaffUsers() {
        return staffUserRepository.findAll().stream()
                .map(this::toStaffUserDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public StaffUserDto createStaffUser(CreateStaffUserRequest request) {
        if (staffUserRepository.existsByEmailIgnoreCase(request.getEmail())) {
            throw new KidsToonException(ErrorCode.CONFLICT, "Staff user already exists with this email");
        }

        StaffUser staff = StaffUser.builder()
                .email(request.getEmail().toLowerCase().trim())
                .passwordHash(passwordEncoder.encode(request.getPassword()))
                .displayName(request.getDisplayName().trim())
                .role(request.getRole())
                .status(StaffUserStatus.ACTIVE)
                .mfaEnabled(true)
                .mfaSecret(null)
                .pendingMfaSecret(encryptionService.encrypt(totpService.generateSecret()))
                .mustChangePassword(true)
                .build();

        return toStaffUserDto(staffUserRepository.save(staff));
    }

    @Transactional
    public StaffUserDto updateStaffRole(UUID staffId, StaffRole newRole) {
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));
        staff.setRole(newRole);
        return toStaffUserDto(staffUserRepository.save(staff));
    }

    @Transactional
    public StaffUserDto updateStaffStatus(UUID staffId, StaffUserStatus newStatus) {
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));
        staff.setStatus(newStatus);
        return toStaffUserDto(staffUserRepository.save(staff));
    }

    @Transactional(readOnly = true)
    public List<TenantSummaryDto> listAllTenants() {
        return tenantRepository.findAll().stream()
                .map(this::toTenantSummaryDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<TenantSummaryDto> listFlaggedTenants() {
        return tenantRepository.findByFlaggedForReviewTrue().stream()
                .map(this::toTenantSummaryDto)
                .toList();
    }

    public TenantSummaryDto toTenantSummaryDto(Tenant tenant) {
        return TenantSummaryDto.builder()
                .id(tenant.getId())
                .name(tenant.getName())
                .type(tenant.getType())
                .planId(tenant.getPlanId())
                .status(tenant.getStatus())
                .country(tenant.getCountry())
                .moderationViolationCount(tenant.getModerationViolationCount())
                .flaggedForReview(tenant.isFlaggedForReview())
                .concurrencyLimit(tenant.getConcurrencyLimit())
                .dailyYoutubeUploadsLimit(tenant.getDailyYoutubeUploadsLimit())
                .createdAt(tenant.getCreatedAt())
                .updatedAt(tenant.getUpdatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public StaffTenantDetailResponse getTenantDetail(UUID tenantId) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        CreditAccount creditAccount = creditAccountRepository.findByTenantId(tenantId).orElse(null);
        long memberCount = membershipRepository.findByTenantId(tenantId).size();
        long videoCount = videoJobRepository.findByTenantId(tenantId, Pageable.unpaged()).getTotalElements();

        return StaffTenantDetailResponse.builder()
                .id(tenant.getId())
                .name(tenant.getName())
                .type(tenant.getType())
                .planId(tenant.getPlanId())
                .status(tenant.getStatus())
                .country(tenant.getCountry())
                .moderationViolationCount(tenant.getModerationViolationCount())
                .flaggedForReview(tenant.isFlaggedForReview())
                .concurrencyLimit(tenant.getConcurrencyLimit())
                .dailyYoutubeUploadsLimit(tenant.getDailyYoutubeUploadsLimit())
                .creditBalance(creditAccount != null ? creditAccount.getBalance() : 0L)
                .lifetimeCreditsGranted(creditAccount != null ? creditAccount.getLifetimeGranted() : 0L)
                .lifetimeCreditsSpent(creditAccount != null ? creditAccount.getLifetimeSpent() : 0L)
                .memberCount(memberCount)
                .videoCount(videoCount)
                .createdAt(tenant.getCreatedAt())
                .build();
    }

    @Transactional
    public void suspendTenant(UUID tenantId, String reason, UUID staffId, String ip) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        tenant.setStatus(TenantStatus.SUSPENDED);
        tenantRepository.save(tenant);

        recordAuditLog(staffId, tenant, "SUSPEND_TENANT", reason, ip,
                String.format("{\"previousStatus\": \"ACTIVE\", \"newStatus\": \"SUSPENDED\"}"));
    }

    @Transactional
    public void unsuspendTenant(UUID tenantId, String reason, UUID staffId, String ip) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        tenant.setStatus(TenantStatus.ACTIVE);
        tenantRepository.save(tenant);

        recordAuditLog(staffId, tenant, "UNSUSPEND_TENANT", reason, ip,
                String.format("{\"previousStatus\": \"SUSPENDED\", \"newStatus\": \"ACTIVE\"}"));
    }

    @Transactional
    public void changeTenantPlan(UUID tenantId, String newPlanId, String reason, UUID staffId, String ip) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        String oldPlan = tenant.getPlanId();
        tenant.setPlanId(newPlanId);
        tenantRepository.save(tenant);

        recordAuditLog(staffId, tenant, "CHANGE_PLAN", reason, ip,
                String.format("{\"oldPlan\": \"%s\", \"newPlan\": \"%s\"}", oldPlan, newPlanId));
    }

    @Transactional
    public void cancelJob(UUID jobId, String reason, UUID staffId, String ip) {
        VideoJob job = videoJobRepository.findById(jobId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + jobId));

        job.setStatus(JobStatus.CANCELLED);
        videoJobRepository.save(job);

        Tenant tenant = job.getTenant();
        recordAuditLog(staffId, tenant, "CANCEL_JOB", reason, ip,
                String.format("{\"jobId\": \"%s\", \"status\": \"CANCELLED\"}", jobId));
    }

    @Transactional
    public String impersonateTenant(StaffImpersonateRequest request, UUID staffId, String ip) {
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));

        if (staff.getRole() != StaffRole.SUPERADMIN && staff.getRole() != StaffRole.SUPPORT) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Only SUPERADMIN or SUPPORT staff may impersonate tenants");
        }

        Tenant target = tenantRepository.findById(request.getTargetTenantId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Target tenant not found"));

        if (request.getReason() == null || request.getReason().trim().length() < 5) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Mandatory audit reason required for impersonation");
        }

        // 1. Audit log
        recordAuditLog(staffId, target, "IMPERSONATE_TENANT_READONLY", request.getReason().trim(), ip,
                String.format("{\"targetTenantName\": \"%s\", \"staffRole\": \"%s\"}", target.getName(), staff.getRole()));

        log.info("Staff {} ({}) impersonated tenant {} with reason: {}",
                staff.getEmail(), staff.getRole(), target.getId(), request.getReason());

        // 2. Return read-only impersonation token (VIEWER role, short-lived)
        return tokenProvider.generateImpersonationToken(staff, target.getId(), request.getReason().trim());
    }

    @Transactional(readOnly = true)
    public Page<StaffAuditLog> listAuditLogs(Pageable pageable) {
        return staffAuditLogRepository.findAllByOrderByCreatedAtDesc(pageable);
    }

    @Transactional
    public void recordStaffAudit(UUID staffId, Tenant tenant, String action, String reason, String ip, String details) {
        recordAuditLog(staffId, tenant, action, reason, ip, details);
    }

    private void recordAuditLog(UUID staffId, Tenant tenant, String action, String reason, String ip, String details) {
        StaffUser staff = staffUserRepository.findById(staffId).orElse(null);
        String previousHash = staffAuditLogRepository.findFirstByOrderByCreatedAtDesc()
                .map(StaffAuditLog::getRecordHash)
                .orElse(uz.kidstoon.common.util.AuditHashUtil.GENESIS_HASH);

        String recordHash = uz.kidstoon.common.util.AuditHashUtil.sha256(
                previousHash + ":" + action + ":" + (staff != null ? staff.getId() : "null")
                        + ":" + (tenant != null ? tenant.getId() : "null") + ":" + reason + ":" + details + ":" + Instant.now()
        );

        StaffAuditLog audit = StaffAuditLog.builder()
                .staffUser(staff)
                .targetTenant(tenant)
                .action(action)
                .reason(reason)
                .details(details != null ? details : "{}")
                .ip(ip)
                .previousHash(previousHash)
                .recordHash(recordHash)
                .build();
        staffAuditLogRepository.save(audit);
    }

    private StaffUserDto toStaffUserDto(StaffUser staff) {
        return StaffUserDto.builder()
                .id(staff.getId())
                .email(staff.getEmail())
                .displayName(staff.getDisplayName())
                .role(staff.getRole())
                .status(staff.getStatus())
                .mfaEnabled(staff.isMfaEnabled())
                .lastLoginAt(staff.getLastLoginAt())
                .createdAt(staff.getCreatedAt())
                .build();
    }

    private io.jsonwebtoken.Claims parseStaffEnrollmentClaims(String token) {
        var claims = tokenProvider.parseAndVerifyType(token, JwtTokenProvider.TYP_MFA_ENROLL);
        if (!"STAFF".equals(claims.get("realm", String.class))) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid staff enrollment ticket realm");
        }
        return claims;
    }

    private String getOrCreateDummyHash() {
        String hash = this.dummyPasswordHash;
        if (hash == null) {
            hash = passwordEncoder.encode("dummy-staff-constant-time-check-password");
            this.dummyPasswordHash = hash;
        }
        return hash;
    }

    private String generateStaffMfaToken(UUID staffId) {
        return tokenProvider.generateMfaToken(staffId, "STAFF", UUID.randomUUID().toString());
    }
}
