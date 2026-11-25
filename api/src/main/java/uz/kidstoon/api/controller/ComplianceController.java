package uz.kidstoon.api.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.AccountDeletionRequest;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.AccountDeletionResponse;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.DataSubjectExportResponse;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.AuditLog;
import uz.kidstoon.domain.entity.CreditLedger;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.AuditLogRepository;
import uz.kidstoon.domain.repository.CreditLedgerRepository;
import uz.kidstoon.domain.repository.PaymentOrderRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.youtube.auth.GoogleOAuthService;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/compliance")
@RequiredArgsConstructor
public class ComplianceController {

    private final UserAccountRepository userRepository;
    private final TenantRepository tenantRepository;
    private final VideoJobRepository jobRepository;
    private final YouTubeAccountRepository ytAccountRepository;
    private final YouTubeChannelRepository channelRepository;
    private final PaymentOrderRepository paymentOrderRepository;
    private final CreditLedgerRepository creditLedgerRepository;
    private final AuditLogRepository auditLogRepository;
    private final GoogleOAuthService oAuthService;

    /**
     * Right to Access / Data Portability (GDPR Art. 15 & 20; Uzbekistan Law No. ZRU-547).
     * Returns an export of all personal and operational data associated with the user.
     */
    @GetMapping("/export")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.USER_SELF)
    @Transactional(readOnly = true)
    public ResponseEntity<DataSubjectExportResponse> exportUserData() {
        TenantContext ctx = TenantContextHolder.getContext().orElse(null);
        if (ctx == null || ctx.getUserId() == null) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "User authentication required");
        }

        UUID userId = ctx.getUserId();
        UUID tenantId = ctx.getTenantId();
        Pageable pageable = PageRequest.of(0, 1000);

        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        Tenant tenant = tenantId != null ? tenantRepository.findById(tenantId).orElse(null) : null;

        Map<String, Object> userProfile = new LinkedHashMap<>();
        userProfile.put("id", user.getId());
        userProfile.put("email", user.getEmail());
        userProfile.put("displayName", user.getDisplayName());
        userProfile.put("locale", user.getLocale());
        userProfile.put("timezone", user.getTimezone());
        userProfile.put("status", user.getStatus());
        userProfile.put("ageConfirmed18Plus", user.isAgeConfirmed18Plus());
        userProfile.put("termsAcceptedVersion", user.getTermsAcceptedVersion());
        userProfile.put("createdAt", user.getCreatedAt());

        Map<String, Object> tenantDetails = new LinkedHashMap<>();
        if (tenant != null) {
            tenantDetails.put("id", tenant.getId());
            tenantDetails.put("name", tenant.getName());
            tenantDetails.put("planId", tenant.getPlanId());
            tenantDetails.put("country", tenant.getCountry());
            tenantDetails.put("status", tenant.getStatus());
            tenantDetails.put("createdAt", tenant.getCreatedAt());
        }

        List<Map<String, Object>> channels = ytAccountRepository.findByTenantId(tenantId).stream()
                .flatMap(acc -> channelRepository.findByAccountId(acc.getId()).stream())
                .map(ch -> Map.<String, Object>of(
                        "channelId", ch.getChannelId(),
                        "title", ch.getTitle(),
                        "handle", ch.getHandle() != null ? ch.getHandle() : "",
                        "defaultLanguage", ch.getDefaultLanguage()
                ))
                .toList();

        List<Map<String, Object>> jobs = (tenant != null ? jobRepository.findByTenantId(tenantId, pageable).getContent() : List.<VideoJob>of()).stream()
                .map(j -> Map.<String, Object>of(
                        "id", j.getId(),
                        "topic", j.getTopic(),
                        "status", j.getStatus().name(),
                        "createdAt", j.getCreatedAt()
                ))
                .toList();

        List<Map<String, Object>> payments = (tenant != null ? paymentOrderRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable).getContent() : List.<PaymentOrder>of()).stream()
                .map(p -> Map.<String, Object>of(
                        "orderId", p.getId(),
                        "provider", p.getProvider().name(),
                        "amount", p.getAmount(),
                        "currency", p.getCurrency(),
                        "status", p.getStatus().name(),
                        "createdAt", p.getCreatedAt()
                ))
                .toList();

        List<Map<String, Object>> credits = (tenant != null ? creditLedgerRepository.findByTenantIdOrderByCreatedAtDesc(tenantId, pageable).getContent() : List.<CreditLedger>of()).stream()
                .map(c -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", c.getId());
                    map.put("delta", c.getDelta());
                    map.put("balanceAfter", c.getBalanceAfter());
                    map.put("reason", c.getReason() != null ? c.getReason().name() : "");
                    map.put("description", c.getDescription() != null ? c.getDescription() : "");
                    map.put("createdAt", c.getCreatedAt());
                    return map;
                })
                .toList();

        List<Map<String, Object>> audits = (tenant != null ? auditLogRepository.findByTenantIdOrderByAtDesc(tenantId, pageable).getContent() : List.<AuditLog>of()).stream()
                .map(a -> {
                    Map<String, Object> map = new LinkedHashMap<>();
                    map.put("id", a.getId());
                    map.put("action", a.getAction());
                    map.put("entityType", a.getEntityType() != null ? a.getEntityType() : "");
                    map.put("at", a.getAt());
                    return map;
                })
                .toList();

        DataSubjectExportResponse response = DataSubjectExportResponse.builder()
                .exportId(UUID.randomUUID())
                .exportedAt(Instant.now())
                .userProfile(userProfile)
                .tenantDetails(tenantDetails)
                .channels(channels)
                .videoJobs(jobs)
                .billingOrders(payments)
                .creditLedger(credits)
                .auditLogs(audits)
                .build();

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"kidstoon-data-export-" + userId + ".json\"")
                .contentType(MediaType.APPLICATION_JSON)
                .body(response);
    }

    /**
     * Right to Erasure / "Right to be Forgotten" (GDPR Art. 17; Uzbekistan Law No. ZRU-547).
     * Anonymizes user PII, revokes and purges YouTube credentials, deactivates tenant,
     * and records immutable compliance audit record.
     */
    @DeleteMapping("/account")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_OWNER_SELF)
    @Transactional
    public ResponseEntity<AccountDeletionResponse> deleteAccount(@Valid @RequestBody AccountDeletionRequest request) {
        TenantContext ctx = TenantContextHolder.getContext().orElse(null);
        if (ctx == null || ctx.getUserId() == null) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "User authentication required");
        }

        UUID userId = ctx.getUserId();
        UUID tenantId = ctx.getTenantId();

        if (!"DELETE".equalsIgnoreCase(request.getConfirmation().trim())) {
            throw new KidsToonException(
                    ErrorCode.VALIDATION_FAILED,
                    "Account deletion requires confirmation phrase 'DELETE'"
            );
        }

        UserAccount user = userRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        log.warn("Initiating Right to Erasure for user {} ({})", user.getEmail(), userId);

        // 1. Revoke and purge all connected YouTube OAuth tokens
        List<YouTubeAccount> ytAccounts = ytAccountRepository.findByTenantId(tenantId);
        for (YouTubeAccount ytAcc : ytAccounts) {
            try {
                oAuthService.disconnectAccount(ytAcc);
            } catch (Exception e) {
                log.warn("Failed to cleanly revoke YouTube account {}: {}", ytAcc.getId(), e.getMessage());
            }
        }

        // 2. Anonymize user PII
        user.setEmail("deleted_" + user.getId() + "@deleted.kidstoon.uz");
        user.setDisplayName("Deleted User");
        user.setPhone(null);
        user.setStatus(UserAccountStatus.DELETED);
        userRepository.save(user);

        // 3. Deactivate tenant
        if (tenantId != null) {
            tenantRepository.findById(tenantId).ifPresent(tenant -> {
                tenant.setStatus(TenantStatus.SUSPENDED);
                tenantRepository.save(tenant);
            });
        }

        // 4. Record audit log entry
        auditLogRepository.save(AuditLog.builder()
                .tenant(tenantId != null ? tenantRepository.findById(tenantId).orElse(null) : null)
                .action("ACCOUNT_RIGHT_TO_ERASURE")
                .entityType("UserAccount")
                .entityId(userId.toString())
                .afterJson("{\"status\":\"DELETED\",\"anonymized\":true}")
                .build());

        log.info("Successfully processed account erasure for user {}", userId);

        return ResponseEntity.ok(AccountDeletionResponse.builder()
                .success(true)
                .message("Your account and personal data have been anonymized and scheduled for permanent deletion.")
                .scheduledPurgeAt(Instant.now())
                .build());
    }
}
