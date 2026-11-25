package uz.kidstoon.api.service;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.enums.*;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.repository.*;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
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

    @Value("${kidstoon.jwt.secret:KidsToonStudioSuperSecretKeyForJwtTokenSigningMustBeAtLeast256BitsLong!}")
    private String jwtSecret;

    @Transactional
    public StaffLoginResponse login(StaffLoginRequest request) {
        StaffUser staff = staffUserRepository.findByEmailIgnoreCase(request.getEmail())
                .orElseThrow(() -> new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid staff credentials"));

        if (staff.getStatus() != StaffUserStatus.ACTIVE) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is suspended");
        }

        if (!passwordEncoder.matches(request.getPassword(), staff.getPasswordHash())) {
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid staff credentials");
        }

        // Staff login requires mandatory MFA
        String mfaToken = generateStaffMfaToken(staff.getId());
        return StaffLoginResponse.builder()
                .staffId(staff.getId())
                .email(staff.getEmail())
                .displayName(staff.getDisplayName())
                .role(staff.getRole())
                .mfaRequired(true)
                .mfaToken(mfaToken)
                .build();
    }

    @Transactional
    public StaffLoginResponse verifyStaffMfa(StaffMfaRequest request) {
        UUID staffId = parseStaffMfaToken(request.getMfaToken());
        StaffUser staff = staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Staff user not found"));

        if (staff.getMfaSecret() != null && !totpService.verifyCode(staff.getMfaSecret(), request.getCode())) {
            throw new KidsToonException(ErrorCode.INVALID_CREDENTIALS, "Invalid 2FA code");
        }

        staff.setLastLoginAt(Instant.now());
        staffUserRepository.save(staff);

        String token = tokenProvider.generateStaffToken(staff);
        return StaffLoginResponse.builder()
                .token(token)
                .staffId(staff.getId())
                .email(staff.getEmail())
                .displayName(staff.getDisplayName())
                .role(staff.getRole())
                .mfaRequired(false)
                .build();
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
        return StaffLoginResponse.builder()
                .token(token)
                .staffId(staff.getId())
                .email(staff.getEmail())
                .displayName(staff.getDisplayName())
                .role(staff.getRole())
                .mfaRequired(false)
                .build();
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
                .mfaSecret(totpService.generateSecret())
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
    public List<Tenant> listAllTenants() {
        return tenantRepository.findAll();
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

        // 2. Return read-only impersonation token (VIEWER role)
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(staff.getEmail())
                .claim("userId", staff.getId().toString())
                .claim("displayName", "Support Impersonation: " + staff.getDisplayName())
                .claim("tenantId", target.getId().toString())
                .claim("tenantRole", TenantRole.VIEWER.name())
                .claim("isStaff", true)
                .claim("staffRole", staff.getRole().name())
                .claim("impersonating", true)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60 * 60 * 1000)) // 1 hour max
                .signWith(key)
                .compact();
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

    private String generateStaffMfaToken(UUID staffId) {
        SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .subject(staffId.toString())
                .claim("type", "STAFF_MFA_TICKET")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 5 * 60 * 1000))
                .signWith(key)
                .compact();
    }

    private UUID parseStaffMfaToken(String mfaToken) {
        try {
            SecretKey key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
            var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(mfaToken).getPayload();
            if (!"STAFF_MFA_TICKET".equals(claims.get("type"))) {
                throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid staff MFA ticket type");
            }
            return UUID.fromString(claims.getSubject());
        } catch (Exception e) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid or expired staff MFA token");
        }
    }
}
