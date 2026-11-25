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
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.BillingDtos.PaymentOrderDto;
import uz.kidstoon.api.dto.BillingDtos.RevenueReportResponse;
import uz.kidstoon.api.dto.BillingDtos.StaffCreditAdjustmentRequest;
import uz.kidstoon.api.dto.BillingDtos.StaffRefundRequest;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.enums.PaymentOrderStatus;
import uz.kidstoon.common.enums.PaymentProviderType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.PaymentOrder;
import uz.kidstoon.domain.entity.StaffAuditLog;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.PaymentOrderRepository;
import uz.kidstoon.domain.repository.StaffAuditLogRepository;
import uz.kidstoon.domain.repository.StaffUserRepository;
import uz.kidstoon.domain.repository.TenantRepository;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Tag(name = "Staff Billing Management", description = "Backoffice staff operations for payments, credit adjustments, refunds, and revenue reporting")
@RestController
@RequestMapping("/api/v1/staff/billing")
@PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_FINANCE')")
@RequiredArgsConstructor
public class StaffBillingController {

    private final PaymentOrderRepository paymentOrderRepository;
    private final TenantRepository tenantRepository;
    private final StaffUserRepository staffUserRepository;
    private final StaffAuditLogRepository staffAuditLogRepository;
    private final CreditService creditService;

    @Operation(summary = "Get paginated directory of payment orders across all tenants")
    @GetMapping("/payments")
    public ResponseEntity<Page<PaymentOrderDto>> listPayments(
            @RequestParam(required = false) PaymentOrderStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, Math.min(size, 100), Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PaymentOrder> orders = (status != null)
                ? paymentOrderRepository.findByStatusOrderByCreatedAtDesc(status, pageable)
                : paymentOrderRepository.findAll(pageable);

        Page<PaymentOrderDto> dtos = orders.map(this::toPaymentOrderDto);
        return ResponseEntity.ok(dtos);
    }

    @Operation(summary = "Perform audited manual credit adjustment for a tenant")
    @PostMapping("/adjust-credits")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    @Transactional
    public ResponseEntity<PaymentOrderDto> adjustCredits(
            @Valid @RequestBody StaffCreditAdjustmentRequest request,
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletRequest servletRequest
    ) {
        if (request.getReason() == null || request.getReason().trim().length() < 5) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Mandatory audit reason required (min 5 chars)");
        }

        Tenant tenant = tenantRepository.findById(request.getTenantId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + request.getTenantId()));

        StaffUser staff = resolveStaffUser(principal);

        // Adjust credits
        if (request.getDelta() > 0) {
            creditService.grantCredits(
                    tenant.getId(),
                    request.getDelta(),
                    CreditLedgerReason.ADMIN_ADJUST,
                    "Staff adjustment by " + staff.getEmail() + ": " + request.getReason(),
                    null
            );
        } else if (request.getDelta() < 0) {
            creditService.reserveCredits(tenant.getId(), null, -request.getDelta());
        }

        // Record Staff Audit Log with cryptographic hash chaining
        String prevHash = staffAuditLogRepository.findFirstByOrderByCreatedAtDesc()
                .map(StaffAuditLog::getRecordHash)
                .orElse(uz.kidstoon.common.util.AuditHashUtil.GENESIS_HASH);
        String details = String.format("{\"delta\": %d, \"tenantId\": \"%s\"}", request.getDelta(), tenant.getId());
        String recHash = uz.kidstoon.common.util.AuditHashUtil.sha256(
                prevHash + ":CREDIT_ADJUSTMENT:" + staff.getId() + ":" + tenant.getId() + ":" + request.getReason() + ":" + details + ":" + Instant.now()
        );

        StaffAuditLog auditLog = StaffAuditLog.builder()
                .staffUser(staff)
                .action("CREDIT_ADJUSTMENT")
                .targetTenant(tenant)
                .reason(request.getReason())
                .ip(servletRequest.getRemoteAddr())
                .details(details)
                .previousHash(prevHash)
                .recordHash(recHash)
                .build();
        staffAuditLogRepository.save(auditLog);

        log.info("Staff {} adjusted credits for tenant {} by {} (reason: '{}')",
                staff.getEmail(), tenant.getId(), request.getDelta(), request.getReason());

        return ResponseEntity.ok(PaymentOrderDto.builder()
                .tenantId(tenant.getId())
                .tenantName(tenant.getName())
                .creditsAmount(creditService.getBalance(tenant.getId()))
                .status(PaymentOrderStatus.PERFORMED)
                .createdAt(Instant.now())
                .build());
    }

    @Operation(summary = "Perform audited refund of a payment order")
    @PostMapping("/refund/{paymentId}")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    @Transactional
    public ResponseEntity<PaymentOrderDto> refundPayment(
            @PathVariable UUID paymentId,
            @Valid @RequestBody StaffRefundRequest request,
            @AuthenticationPrincipal UserPrincipal principal,
            HttpServletRequest servletRequest
    ) {
        PaymentOrder order = paymentOrderRepository.findById(paymentId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Payment order not found: " + paymentId));

        StaffUser staff = resolveStaffUser(principal);

        order.setStatus(PaymentOrderStatus.CANCELLED);
        order.setCancelTime(Instant.now());
        order.setCancelReason(2); // Cancelled by admin
        paymentOrderRepository.save(order);

        // Record Staff Audit Log with cryptographic hash chaining
        String prevHash = staffAuditLogRepository.findFirstByOrderByCreatedAtDesc()
                .map(StaffAuditLog::getRecordHash)
                .orElse(uz.kidstoon.common.util.AuditHashUtil.GENESIS_HASH);
        String details = String.format("{\"orderId\": \"%s\", \"amount\": %s, \"provider\": \"%s\"}",
                order.getId(), order.getAmount(), order.getProvider());
        String recHash = uz.kidstoon.common.util.AuditHashUtil.sha256(
                prevHash + ":PAYMENT_REFUND:" + staff.getId() + ":" + order.getTenant().getId() + ":" + request.getReason() + ":" + details + ":" + Instant.now()
        );

        StaffAuditLog auditLog = StaffAuditLog.builder()
                .staffUser(staff)
                .action("PAYMENT_REFUND")
                .targetTenant(order.getTenant())
                .reason(request.getReason())
                .ip(servletRequest.getRemoteAddr())
                .details(details)
                .previousHash(prevHash)
                .recordHash(recHash)
                .build();
        staffAuditLogRepository.save(auditLog);

        log.info("Staff {} refunded payment order {} (reason: '{}')",
                staff.getEmail(), order.getId(), request.getReason());

        return ResponseEntity.ok(toPaymentOrderDto(order));
    }

    @Operation(summary = "Evict active plans cache")
    @PostMapping("/plans/cache/evict")
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    @org.springframework.cache.annotation.CacheEvict(value = uz.kidstoon.api.config.CacheConfig.CACHE_PLANS, allEntries = true)
    public ResponseEntity<Void> evictPlanCache() {
        log.info("Staff evicted active plans cache");
        return ResponseEntity.noContent().build();
    }

    @Operation(summary = "Get aggregated revenue report across all currencies and payment providers")
    @GetMapping("/revenue")
    public ResponseEntity<RevenueReportResponse> getRevenueReport() {
        List<PaymentOrder> performedOrders = paymentOrderRepository.findAll().stream()
                .filter(o -> o.getStatus() == PaymentOrderStatus.PERFORMED)
                .toList();

        BigDecimal totalUzs = BigDecimal.ZERO;
        BigDecimal totalUsd = BigDecimal.ZERO;
        long totalCredits = 0L;

        for (PaymentOrder o : performedOrders) {
            if ("USD".equalsIgnoreCase(o.getCurrency())) {
                totalUsd = totalUsd.add(o.getAmount());
            } else {
                totalUzs = totalUzs.add(o.getAmount());
            }
            totalCredits += (o.getCreditsAmount() != null ? o.getCreditsAmount() : 0L);
        }

        return ResponseEntity.ok(RevenueReportResponse.builder()
                .totalUzs(totalUzs)
                .totalUsd(totalUsd)
                .totalCreditsPurchased(totalCredits)
                .successfulOrdersCount((long) performedOrders.size())
                .build());
    }

    private StaffUser resolveStaffUser(UserPrincipal principal) {
        UUID staffId = (principal != null && principal.getId() != null)
                ? principal.getId()
                : uz.kidstoon.common.tenant.TenantContextHolder.getContext()
                        .map(uz.kidstoon.common.tenant.TenantContext::getStaffId)
                        .orElseThrow(() -> new KidsToonException(ErrorCode.UNAUTHORIZED, "Authenticated staff context required"));
        return staffUserRepository.findById(staffId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.UNAUTHORIZED, "Staff user not found: " + staffId));
    }

    private PaymentOrderDto toPaymentOrderDto(PaymentOrder order) {
        return PaymentOrderDto.builder()
                .id(order.getId())
                .tenantId(order.getTenant() != null ? order.getTenant().getId() : null)
                .tenantName(order.getTenant() != null ? order.getTenant().getName() : null)
                .provider(order.getProvider())
                .externalTransactionId(order.getExternalTransactionId())
                .amount(order.getAmount())
                .currency(order.getCurrency())
                .creditsAmount(order.getCreditsAmount())
                .status(order.getStatus())
                .performTime(order.getPerformTime())
                .createdAt(order.getCreatedAt())
                .build();
    }
}
