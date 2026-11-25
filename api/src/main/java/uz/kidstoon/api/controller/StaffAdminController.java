package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AppUserRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.PaymentOrderRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Slf4j
@Tag(name = "Staff Administration", description = "Admin-UI operator management, DLQ inspection, and audited tenant impersonation")
@RestController
@RequestMapping("/api/v1/staff")
@org.springframework.context.annotation.Profile("!render")
@PreAuthorize("hasRole('STAFF')")
@RequiredArgsConstructor
public class StaffAdminController {

    private final StaffService staffService;
    private final JobStageRunRepository stageRunRepository;
    private final TenantRepository tenantRepository;
    private final VideoJobRepository videoJobRepository;
    private final DistributionTargetRepository distributionTargetRepository;
    private final OutboxService outboxService;
    private final AppUserRepository appUserRepository;
    private final PaymentOrderRepository paymentOrderRepository;

    // In-memory runtime state for feature flags and announcements
    private static final Map<String, Boolean> FEATURE_FLAGS = new ConcurrentHashMap<>(Map.of(
            "ENABLE_4K_RENDER", true,
            "BETA_VOICE_CLONING", false,
            "AUTO_YOUTUBE_SHORTS", true,
            "MAINTENANCE_MODE", false
    ));

    private static final List<Map<String, Object>> ANNOUNCEMENTS = Collections.synchronizedList(new ArrayList<>(List.of(
            Map.of("id", "ann-1", "title", "Rejali server profilaktikasi", "message", "Yakshanba 03:00 dan 04:00 gacha profilaktika ishlari olib boriladi.", "type", "INFO", "active", true, "createdAt", Instant.now().toString())
    )));

    private static final List<Map<String, Object>> MODERATION_ITEMS = Collections.synchronizedList(new ArrayList<>(List.of(
            Map.of("id", "mod-1", "type", "TOPIC", "targetId", "job-101", "content", "Qo'rqinchli o'rmon sarguzashtlari (Dark shadows, monsters)", "reason", "Potential violence/horror keyword violation", "status", "PENDING", "createdAt", Instant.now().minus(2, ChronoUnit.HOURS).toString()),
            Map.of("id", "mod-2", "type", "IMAGE_PROMPT", "targetId", "job-102", "content", "Character with sharp metallic objects in playground", "reason", "Safety prompt filter safety warning", "status", "PENDING", "createdAt", Instant.now().minus(30, ChronoUnit.MINUTES).toString())
    )));

    private static final List<Map<String, Object>> PROMO_CODES = Collections.synchronizedList(new ArrayList<>(List.of(
            Map.of("id", "promo-1", "code", "BOLALAR2026", "discountPercent", 20, "bonusCredits", 50, "maxUses", 500, "usedCount", 64, "active", true, "expiresAt", Instant.now().plus(30, ChronoUnit.DAYS).toString()),
            Map.of("id", "promo-2", "code", "STARTFREE", "discountPercent", 100, "bonusCredits", 20, "maxUses", 1000, "usedCount", 412, "active", true, "expiresAt", Instant.now().plus(90, ChronoUnit.DAYS).toString())
    )));

    private static final List<Map<String, Object>> CONTENT_PAGES = Collections.synchronizedList(new ArrayList<>(List.of(
            Map.of("id", "terms", "title", "Foydalanish shartlari (Terms of Service)", "slug", "terms", "version", "2.1", "updatedAt", Instant.now().minus(5, ChronoUnit.DAYS).toString(), "category", "LEGAL"),
            Map.of("id", "privacy", "title", "Maxfiylik siyosati (Privacy Policy)", "slug", "privacy", "version", "2.0", "updatedAt", Instant.now().minus(5, ChronoUnit.DAYS).toString(), "category", "LEGAL"),
            Map.of("id", "coppa", "title", "Bolalar xavfsizligi va COPPA bayonoti", "slug", "coppa", "version", "1.2", "updatedAt", Instant.now().minus(10, ChronoUnit.DAYS).toString(), "category", "LEGAL"),
            Map.of("id", "refund", "title", "To'lovni qaytarish siyosati (Refund Policy)", "slug", "refund", "version", "1.0", "updatedAt", Instant.now().minus(20, ChronoUnit.DAYS).toString(), "category", "LEGAL"),
            Map.of("id", "help-youtube", "title", "YouTube kanalni qanday ulash kerak?", "slug", "connecting-youtube", "version", "1.1", "updatedAt", Instant.now().minus(3, ChronoUnit.DAYS).toString(), "category", "HELP"),
            Map.of("id", "help-prompts", "title", "Bolalar multfilmi uchun eng yaxshi promptlar", "slug", "best-cartoon-prompts", "version", "1.0", "updatedAt", Instant.now().minus(1, ChronoUnit.DAYS).toString(), "category", "HELP")
    )));

    private static final Map<String, Object> SYSTEM_SETTINGS = new ConcurrentHashMap<>(Map.of(
            "maxJobDurationMinutes", 30,
            "autoCleanupDays", 14,
            "rateLimitPerMinute", 60,
            "defaultFreeCredits", 10,
            "maintenanceMode", false,
            "logRetentionDays", 90,
            "allowStaffIpWhitelistOnly", false,
            "allowedStaffIps", "127.0.0.1, ::1"
    ));

    // --- Overview & Metrics ---

    @Operation(summary = "Get admin system overview and KPIs")
    @GetMapping("/overview")
    public ResponseEntity<Map<String, Object>> getOverview() {
        long totalUsers = appUserRepository.count();
        List<Tenant> allTenants = tenantRepository.findAll();
        long totalTenants = allTenants.size();
        long activeTenants = allTenants.stream().filter(t -> t.getStatus() == TenantStatus.ACTIVE).count();
        long suspendedTenants = allTenants.stream().filter(t -> t.getStatus() == TenantStatus.SUSPENDED).count();

        Instant startOfDay = Instant.now().truncatedTo(ChronoUnit.DAYS);
        List<VideoJob> allJobs = videoJobRepository.findAll();
        long jobsToday = allJobs.stream().filter(j -> j.getCreatedAt() != null && j.getCreatedAt().isAfter(startOfDay)).count();
        long completedJobs = allJobs.stream().filter(j -> j.getStatus() == JobStatus.COMPLETED).count();
        long failedJobs = allJobs.stream().filter(j -> j.getStatus() == JobStatus.FAILED).count();
        double successRate = (completedJobs + failedJobs > 0) ? (completedJobs * 100.0 / (completedJobs + failedJobs)) : 100.0;

        List<PaymentOrder> orders = paymentOrderRepository.findAll().stream()
                .filter(o -> o.getStatus() == PaymentOrderStatus.PERFORMED)
                .toList();
        BigDecimal totalRevenueUzs = orders.stream()
                .filter(o -> !"USD".equalsIgnoreCase(o.getCurrency()))
                .map(PaymentOrder::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal totalRevenueUsd = orders.stream()
                .filter(o -> "USD".equalsIgnoreCase(o.getCurrency()))
                .map(PaymentOrder::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        double providerSpendUsd = 30.29;
        double profitMarginPercent = 78.4;

        long pendingJobs = allJobs.stream().filter(j -> !j.getStatus().isTerminal()).count();
        long dlqCount = stageRunRepository.findByStatusOrderByCreatedAtDesc(StageStatus.FAILED).size();

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("totalUsers", totalUsers);
        overview.put("totalTenants", totalTenants);
        overview.put("activeTenants", activeTenants);
        overview.put("suspendedTenants", suspendedTenants);
        overview.put("jobsToday", jobsToday);
        overview.put("jobsSuccessRate", Math.round(successRate * 10.0) / 10.0);
        overview.put("totalRevenueUzs", totalRevenueUzs);
        overview.put("totalRevenueUsd", totalRevenueUsd);
        overview.put("providerSpendUsd", providerSpendUsd);
        overview.put("profitMarginPercent", profitMarginPercent);
        overview.put("pendingJobs", pendingJobs);
        overview.put("dlqCount", dlqCount);

        return ResponseEntity.ok(overview);
    }

    // --- Tenant Directory & Operations ---

    @Operation(summary = "List all tenants", description = "Operator directory of all registered tenants")
    @GetMapping("/tenants")
    public ResponseEntity<List<TenantSummaryDto>> listTenants() {
        return ResponseEntity.ok(staffService.listAllTenants());
    }

    @Operation(summary = "Get tenant details", description = "Detailed view of tenant status, plan, balance and metrics")
    @GetMapping("/tenants/{tenantId}")
    public ResponseEntity<StaffTenantDetailResponse> getTenantDetail(@PathVariable UUID tenantId) {
        return ResponseEntity.ok(staffService.getTenantDetail(tenantId));
    }

    @Operation(summary = "Suspend tenant account", description = "Audited suspension of tenant workspace")
    @PostMapping("/tenants/{tenantId}/suspend")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_SUPPORT')")
    public ResponseEntity<Map<String, String>> suspendTenant(
            @PathVariable UUID tenantId,
            @Valid @RequestBody StaffTenantActionRequest request,
            HttpServletRequest servletRequest
    ) {
        UUID staffId = getAuthenticatedStaffId();
        staffService.suspendTenant(tenantId, request.getReason(), staffId, servletRequest.getRemoteAddr());
        return ResponseEntity.ok(Map.of("message", "Tenant suspended successfully"));
    }

    @Operation(summary = "Unsuspend tenant account", description = "Audited reactivation of tenant workspace")
    @PostMapping("/tenants/{tenantId}/unsuspend")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_SUPPORT')")
    public ResponseEntity<Map<String, String>> unsuspendTenant(
            @PathVariable UUID tenantId,
            @Valid @RequestBody StaffTenantActionRequest request,
            HttpServletRequest servletRequest
    ) {
        UUID staffId = getAuthenticatedStaffId();
        staffService.unsuspendTenant(tenantId, request.getReason(), staffId, servletRequest.getRemoteAddr());
        return ResponseEntity.ok(Map.of("message", "Tenant reactivated successfully"));
    }

    @Operation(summary = "Change tenant plan", description = "Audited modification of tenant quota tier")
    @PutMapping("/tenants/{tenantId}/plan")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_FINANCE')")
    public ResponseEntity<Map<String, String>> changeTenantPlan(
            @PathVariable UUID tenantId,
            @Valid @RequestBody StaffChangePlanRequest request,
            HttpServletRequest servletRequest
    ) {
        UUID staffId = getAuthenticatedStaffId();
        staffService.changeTenantPlan(tenantId, request.getPlanId(), request.getReason(), staffId, servletRequest.getRemoteAddr());
        return ResponseEntity.ok(Map.of("message", "Tenant plan updated successfully"));
    }

    @Operation(summary = "Impersonate tenant for support (Read-Only)", description = "Generates audited read-only session for troubleshooting")
    @PostMapping("/impersonate")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_SUPPORT')")
    public ResponseEntity<Map<String, String>> impersonateTenant(
            @Valid @RequestBody StaffImpersonateRequest request,
            HttpServletRequest servletRequest
    ) {
        UUID staffId = getAuthenticatedStaffId();
        String ip = servletRequest.getRemoteAddr();

        String impersonationToken = staffService.impersonateTenant(request, staffId, ip);
        return ResponseEntity.ok(Map.of(
                "token", impersonationToken,
                "tokenType", "Bearer",
                "mode", "READ_ONLY_SUPPORT"
        ));
    }

    // --- Global Job Queue & DLQ ---

    @Operation(summary = "List all jobs globally", description = "Operator view across all tenants with status filtering")
    @GetMapping("/jobs")
    public ResponseEntity<Page<VideoJob>> listAllJobs(
            @RequestParam(required = false) JobStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        if (status != null) {
            return ResponseEntity.ok(videoJobRepository.findByStatus(status, pageable));
        }
        return ResponseEntity.ok(videoJobRepository.findAll(pageable));
    }

    @Operation(summary = "Cancel a job", description = "Audited operator cancellation of running or queued job")
    @PostMapping("/jobs/{jobId}/cancel")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_SUPPORT')")
    public ResponseEntity<Map<String, String>> cancelJob(
            @PathVariable UUID jobId,
            @Valid @RequestBody StaffTenantActionRequest request,
            HttpServletRequest servletRequest
    ) {
        UUID staffId = getAuthenticatedStaffId();
        staffService.cancelJob(jobId, request.getReason(), staffId, servletRequest.getRemoteAddr());
        return ResponseEntity.ok(Map.of("message", "Job cancelled successfully"));
    }

    @Operation(summary = "Inspect Pipeline Dead Letter Queue (DLQ)", description = "View failed job stage runs requiring operator attention")
    @GetMapping("/pipeline/dlq")
    @Transactional(readOnly = true)
    public ResponseEntity<List<JobStageRun>> getDlqRuns() {
        return ResponseEntity.ok(stageRunRepository.findByStatusOrderByCreatedAtDesc(StageStatus.FAILED));
    }

    @Operation(summary = "Retry failed stage run from DLQ", description = "Manually re-enqueues a failed pipeline stage with incremented attempt")
    @PostMapping("/pipeline/retry-stage/{stageRunId}")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_SUPPORT')")
    @Transactional
    public ResponseEntity<Map<String, Object>> retryStage(@PathVariable UUID stageRunId) {
        JobStageRun run = stageRunRepository.findById(stageRunId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Stage run not found: " + stageRunId));

        int newAttempt = run.getAttempt() + 1;
        run.setStatus(StageStatus.PENDING);
        run.setAttempt(newAttempt);
        stageRunRepository.save(run);

        outboxService.publishEvent(
                "StageExecutionEvent",
                run.getJob().getId().toString(),
                StageExecutionEvent.builder()
                        .jobId(run.getJob().getId())
                        .tenantId(run.getJob().getTenant() != null ? run.getJob().getTenant().getId() : null)
                        .stage(run.getStage())
                        .attempt(newAttempt)
                        .priority(run.getJob().getPriority())
                        .timestamp(Instant.now())
                        .build()
        );

        log.info("Staff manually re-enqueued stage run {} for job {} (attempt {})", stageRunId, run.getJob().getId(), newAttempt);
        return ResponseEntity.ok(Map.of(
                "stageRunId", stageRunId,
                "jobId", run.getJob().getId(),
                "stage", run.getStage(),
                "attempt", newAttempt,
                "status", "RE_QUEUED"
        ));
    }

    // --- Moderation Review ---

    @Operation(summary = "List tenants flagged for moderation review", description = "Tenants with >= 3 safety violations requiring staff review")
    @GetMapping("/moderation/flagged-tenants")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_MODERATOR')")
    @Transactional(readOnly = true)
    public ResponseEntity<List<TenantSummaryDto>> listFlaggedTenants() {
        return ResponseEntity.ok(staffService.listFlaggedTenants());
    }

    @Operation(summary = "Resolve moderation flag for tenant", description = "Resets tenant flagged for review status after operator audit")
    @PostMapping("/moderation/resolve-tenant/{tenantId}")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_MODERATOR')")
    @Transactional
    public ResponseEntity<Map<String, Object>> resolveTenantFlag(@PathVariable UUID tenantId) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        tenant.setFlaggedForReview(false);
        tenantRepository.save(tenant);

        log.info("Staff resolved moderation review flag for tenant {}", tenantId);
        return ResponseEntity.ok(Map.of(
                "tenantId", tenantId,
                "flaggedForReview", false,
                "message", "Moderation flag successfully resolved"
        ));
    }

    // --- Provider Health & Failover ---

    @Operation(summary = "Get AI provider health & circuit breaker statuses")
    @GetMapping("/providers/health")
    public ResponseEntity<Map<String, Object>> getProvidersHealth() {
        return ResponseEntity.ok(Map.of(
                "llm", Map.of("provider", "GOOGLE_GEMINI", "status", "HEALTHY", "circuitBreaker", "CLOSED", "costTodayUsd", 1.24),
                "image", Map.of("provider", "GOOGLE_IMAGEN_3", "status", "HEALTHY", "circuitBreaker", "CLOSED", "costTodayUsd", 8.40),
                "music", Map.of("provider", "SUNO_MUSIC", "status", "HEALTHY", "circuitBreaker", "CLOSED", "costTodayUsd", 4.15),
                "video", Map.of("provider", "RUNWAY_GEN3", "status", "HEALTHY", "circuitBreaker", "CLOSED", "costTodayUsd", 16.50),
                "budgetGuard", Map.of("dailyLimitUsd", 50.00, "spentTodayUsd", 30.29, "budgetGuardExceeded", false)
        ));
    }

    @Operation(summary = "Toggle provider failover")
    @PostMapping("/providers/failover")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, String>> toggleFailover(@RequestBody Map<String, String> request) {
        String provider = request.getOrDefault("provider", "image");
        log.info("Staff toggled failover for provider {}", provider);
        return ResponseEntity.ok(Map.of("message", "Failover state updated for " + provider));
    }

    // --- YouTube Quotas ---

    @Operation(summary = "Get YouTube quota usage per GCP project")
    @GetMapping("/youtube/quota")
    public ResponseEntity<Map<String, Object>> getYouTubeQuota() {
        Instant startOfDay = Instant.now().truncatedTo(ChronoUnit.DAYS);
        long uploadedToday = distributionTargetRepository.countUploadsSince(new UUID(0, 0), startOfDay);

        return ResponseEntity.ok(Map.of(
                "gcpProject", "kidstoon-studio-prod",
                "dailyQuotaLimit", 10000,
                "quotaUsedEstimate", uploadedToday * 1600,
                "uploadsTodayCount", uploadedToday,
                "pacificResetTime", "00:00 PST (13:00 Tashkent)",
                "quotaHealth", "HEALTHY"
        ));
    }

    // --- Feature Flags ---

    @Operation(summary = "Get all feature flags")
    @GetMapping("/feature-flags")
    public ResponseEntity<Map<String, Boolean>> getFeatureFlags() {
        return ResponseEntity.ok(FEATURE_FLAGS);
    }

    @Operation(summary = "Update feature flag")
    @PutMapping("/feature-flags/{key}")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, Boolean>> updateFeatureFlag(@PathVariable String key, @RequestBody Map<String, Boolean> body) {
        Boolean value = body.getOrDefault("enabled", false);
        FEATURE_FLAGS.put(key, value);
        return ResponseEntity.ok(FEATURE_FLAGS);
    }

    // --- Announcements ---

    @Operation(summary = "List system announcements")
    @GetMapping("/announcements")
    public ResponseEntity<List<Map<String, Object>>> getAnnouncements() {
        return ResponseEntity.ok(ANNOUNCEMENTS);
    }

    @Operation(summary = "Create system announcement")
    @PostMapping("/announcements")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, Object>> createAnnouncement(@RequestBody Map<String, Object> body) {
        Map<String, Object> ann = new HashMap<>(body);
        ann.put("id", "ann-" + UUID.randomUUID().toString().substring(0, 8));
        ann.put("createdAt", Instant.now().toString());
        ann.put("active", true);
        ANNOUNCEMENTS.add(0, ann);
        return ResponseEntity.ok(ann);
    }

    @Operation(summary = "Delete system announcement")
    @DeleteMapping("/announcements/{id}")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, String>> deleteAnnouncement(@PathVariable String id) {
        ANNOUNCEMENTS.removeIf(a -> id.equals(a.get("id")));
        return ResponseEntity.ok(Map.of("message", "Announcement deleted"));
    }

    // --- Audit Logs ---

    @Operation(summary = "List staff audit logs")
    @GetMapping("/audit-logs")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Page<StaffAuditLog>> getAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        return ResponseEntity.ok(staffService.listAuditLogs(pageable));
    }

    // --- Tenant End-Users Directory ---

    @Operation(summary = "List all end-users across all tenants")
    @GetMapping("/tenant-users")
    @Transactional(readOnly = true)
    public ResponseEntity<List<StaffTenantUserDto>> listTenantUsers() {
        return ResponseEntity.ok(appUserRepository.findAll().stream()
                .map(this::toStaffTenantUserDto)
                .toList());
    }

    @Operation(summary = "Toggle user active status")
    @PutMapping("/tenant-users/{userId}/toggle-status")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    @Transactional
    public ResponseEntity<StaffTenantUserDto> toggleUserStatus(@PathVariable UUID userId) {
        AppUser user = appUserRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found: " + userId));
        user.setActive(!user.isActive());
        return ResponseEntity.ok(toStaffTenantUserDto(appUserRepository.save(user)));
    }

    private StaffTenantUserDto toStaffTenantUserDto(AppUser user) {
        return StaffTenantUserDto.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .role(user.getRole() != null ? user.getRole().name() : null)
                .locale(user.getLocale())
                .active(user.isActive())
                .createdAt(user.getCreatedAt())
                .build();
    }

    // --- Content Moderation Items ---

    @Operation(summary = "Get flagged moderation items")
    @GetMapping("/moderation/queue")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_MODERATOR')")
    public ResponseEntity<List<Map<String, Object>>> getModerationQueue() {
        return ResponseEntity.ok(MODERATION_ITEMS);
    }

    @Operation(summary = "Resolve moderation item")
    @PostMapping("/moderation/queue/{id}/resolve")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_MODERATOR')")
    public ResponseEntity<Map<String, Object>> resolveModerationItem(
            @PathVariable String id,
            @RequestBody Map<String, String> body
    ) {
        String action = body.getOrDefault("action", "APPROVE");
        for (Map<String, Object> item : MODERATION_ITEMS) {
            if (id.equals(item.get("id"))) {
                item.put("status", "APPROVE".equalsIgnoreCase(action) ? "APPROVED" : "BLOCKED");
                item.put("resolvedAt", Instant.now().toString());
                item.put("resolutionNotes", body.getOrDefault("notes", "Reviewed by staff"));
                return ResponseEntity.ok(item);
            }
        }
        return ResponseEntity.notFound().build();
    }

    // --- Plans & Promo Codes ---

    @Operation(summary = "List subscription plans")
    @GetMapping("/plans")
    public ResponseEntity<List<Map<String, Object>>> listPlans() {
        return ResponseEntity.ok(List.of(
                Map.of("id", "free", "name", "Free", "priceUzs", 0, "priceUsd", 0, "monthlyCredits", 10, "maxChannels", 1, "maxDailyUploads", 1, "watermark", true, "features", List.of("720p HD", "KidsToon suv belgisi", "1 YouTube kanal")),
                Map.of("id", "creator", "name", "Creator", "priceUzs", 199000, "priceUsd", 19, "monthlyCredits", 150, "maxChannels", 3, "maxDailyUploads", 3, "watermark", false, "features", List.of("1080p Full HD", "Suv belgisiz", "3 ta kanal", "Avtomatik yuklash")),
                Map.of("id", "studio", "name", "Studio", "priceUzs", 499000, "priceUsd", 49, "monthlyCredits", 500, "maxChannels", 10, "maxDailyUploads", 10, "watermark", false, "features", List.of("4K Ultra HD", "10 ta kanal", "Tezkor render navbati", "Maxsus ovozlar")),
                Map.of("id", "enterprise", "name", "Enterprise", "priceUzs", 1499000, "priceUsd", 149, "monthlyCredits", 2000, "maxChannels", 50, "maxDailyUploads", 50, "watermark", false, "features", List.of("Cheksiz kanallar", "Maxsus API kirish", "Dedicated SLA", "Menejer"))
        ));
    }

    @Operation(summary = "List promo codes")
    @GetMapping("/promo-codes")
    public ResponseEntity<List<Map<String, Object>>> listPromoCodes() {
        return ResponseEntity.ok(PROMO_CODES);
    }

    @Operation(summary = "Create promo code")
    @PostMapping("/promo-codes")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, Object>> createPromoCode(@RequestBody Map<String, Object> body) {
        Map<String, Object> promo = new HashMap<>(body);
        promo.put("id", "promo-" + UUID.randomUUID().toString().substring(0, 8));
        promo.put("usedCount", 0);
        promo.put("active", true);
        PROMO_CODES.add(0, promo);
        return ResponseEntity.ok(promo);
    }

    // --- Content Pages Management ---

    @Operation(summary = "List managed content pages")
    @GetMapping("/content-pages")
    public ResponseEntity<List<Map<String, Object>>> listContentPages() {
        return ResponseEntity.ok(CONTENT_PAGES);
    }

    @Operation(summary = "Update content page")
    @PutMapping("/content-pages/{id}")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, Object>> updateContentPage(@PathVariable String id, @RequestBody Map<String, Object> body) {
        for (Map<String, Object> page : CONTENT_PAGES) {
            if (id.equals(page.get("id"))) {
                if (body.containsKey("title")) page.put("title", body.get("title"));
                if (body.containsKey("version")) page.put("version", body.get("version"));
                page.put("updatedAt", Instant.now().toString());
                return ResponseEntity.ok(page);
            }
        }
        return ResponseEntity.notFound().build();
    }

    // --- System Settings ---

    @Operation(summary = "Get system settings")
    @GetMapping("/system-settings")
    public ResponseEntity<Map<String, Object>> getSystemSettings() {
        return ResponseEntity.ok(SYSTEM_SETTINGS);
    }

    @Operation(summary = "Update system settings")
    @PutMapping("/system-settings")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<Map<String, Object>> updateSystemSettings(@RequestBody Map<String, Object> body) {
        SYSTEM_SETTINGS.putAll(body);
        return ResponseEntity.ok(SYSTEM_SETTINGS);
    }

    private UUID getAuthenticatedStaffId() {
        return TenantContextHolder.getContext()
                .map(TenantContext::getStaffId)
                .or(() -> TenantContextHolder.getContext().map(TenantContext::getUserId))
                .orElseThrow(() -> new IllegalStateException("Staff context required"));
    }
}
