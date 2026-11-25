package uz.kidstoon.domain.provider;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.ProviderCallLog;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.TenantBudgetGuard;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.ProviderCallLogRepository;
import uz.kidstoon.domain.repository.TenantBudgetGuardRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.math.BigDecimal;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ProviderCostTracker {

    private final ProviderCallLogRepository callLogRepository;
    private final TenantBudgetGuardRepository budgetGuardRepository;
    private final TenantRepository tenantRepository;
    private final VideoJobRepository videoJobRepository;
    private final uz.kidstoon.domain.repository.ApiCostLedgerRepository apiCostLedgerRepository;

    private static final BigDecimal UZS_PER_USD = new BigDecimal("12800.00");

    @Transactional(readOnly = true)
    public void validateBudget(UUID tenantId, BigDecimal estimatedCostUsd) {
        UUID resolvedTenantId = tenantId != null ? tenantId : TenantContextHolder.getTenantId().orElse(null);
        if (resolvedTenantId == null) {
            throw new KidsToonException(
                    ErrorCode.ACCESS_DENIED,
                    "Tenant context is required for provider budget validation"
            );
        }

        TenantBudgetGuard guard = budgetGuardRepository.findByTenantId(resolvedTenantId).orElse(null);
        if (guard != null) {
            if (guard.isDailyBudgetExceeded(estimatedCostUsd)) {
                log.warn("Daily budget exceeded for tenant {}: current={}, limit={}",
                        resolvedTenantId, guard.getCurrentDaySpentUsd(), guard.getDailyBudgetUsd());
                throw new KidsToonException(ErrorCode.BUDGET_EXCEEDED, "Tenant daily budget exceeded");
            }
            if (guard.isMonthlyBudgetExceeded(estimatedCostUsd)) {
                log.warn("Monthly budget exceeded for tenant {}: current={}, limit={}",
                        resolvedTenantId, guard.getCurrentMonthSpentUsd(), guard.getMonthlyBudgetUsd());
                throw new KidsToonException(ErrorCode.BUDGET_EXCEEDED, "Tenant monthly budget exceeded");
            }
        }
    }

    @Transactional
    public ProviderCallLog recordCall(
            UUID tenantId,
            UUID jobId,
            String providerType,
            String providerName,
            String operation,
            Integer promptTokens,
            Integer completionTokens,
            Integer unitsCount,
            long durationMs,
            BigDecimal costUsd,
            String status,
            String errorMessage
    ) {
        BigDecimal actualCostUsd = costUsd != null ? costUsd : BigDecimal.ZERO;
        BigDecimal costUzs = actualCostUsd.multiply(UZS_PER_USD);

        UUID resolvedTenantId = tenantId != null ? tenantId : TenantContextHolder.getTenantId().orElse(null);
        UUID resolvedJobId = jobId != null ? jobId : resolveJobIdFromMdc();

        Tenant resolvedTenant = resolvedTenantId != null ? tenantRepository.findById(resolvedTenantId).orElse(null) : null;
        VideoJob job = resolvedJobId != null ? videoJobRepository.findById(resolvedJobId).orElse(null) : null;
        if (resolvedTenant == null && job != null && job.getTenant() != null) {
            resolvedTenant = job.getTenant();
        }
        final Tenant tenant = resolvedTenant;

        ProviderCallLog logEntry = ProviderCallLog.builder()
                .tenant(tenant)
                .job(job)
                .providerType(providerType)
                .providerName(providerName)
                .operation(operation)
                .promptTokens(promptTokens)
                .completionTokens(completionTokens)
                .unitsCount(unitsCount)
                .durationMs(durationMs)
                .costUsd(actualCostUsd)
                .costUzs(costUzs)
                .status(status)
                .errorMessage(errorMessage)
                .build();

        ProviderCallLog saved = callLogRepository.save(logEntry);

        // Update tenant budget guard
        if (tenant != null && actualCostUsd.compareTo(BigDecimal.ZERO) > 0) {
            TenantBudgetGuard guard = budgetGuardRepository.findByTenantId(tenant.getId())
                    .orElseGet(() -> {
                        TenantBudgetGuard newGuard = TenantBudgetGuard.builder()
                                .tenant(tenant)
                                .build();
                        return budgetGuardRepository.save(newGuard);
                    });
            guard.recordSpend(actualCostUsd);
            budgetGuardRepository.save(guard);
        }

        // Add to job cost
        if (job != null && actualCostUsd.compareTo(BigDecimal.ZERO) > 0) {
            job.addCost(actualCostUsd);
            videoJobRepository.save(job);

            // Alert if job provider cost exceeds charged credits value (1 credit ~ $0.05)
            if (job.getCreditsCharged() != null && job.getCreditsCharged() > 0) {
                BigDecimal chargedValueUsd = BigDecimal.valueOf(job.getCreditsCharged()).multiply(new BigDecimal("0.05"));
                if (job.getCostUsd().compareTo(chargedValueUsd) > 0) {
                    log.warn("ALERT_JOB_COST_OVERRUN: Job {} cost ${} exceeds charged credits value ${} ({} credits charged) for tenant {}",
                            job.getId(), job.getCostUsd(), chargedValueUsd, job.getCreditsCharged(),
                            tenant != null ? tenant.getId() : "null");
                }
            }
        }

        // Record in ApiCostLedger for itemized audit and margin analysis
        if (tenant != null) {
            uz.kidstoon.domain.entity.ApiCostLedger ledger = uz.kidstoon.domain.entity.ApiCostLedger.builder()
                    .tenant(tenant)
                    .job(job)
                    .provider(providerName != null ? providerName : providerType)
                    .operation(operation != null ? operation : "UNKNOWN")
                    .units(unitsCount != null ? unitsCount : 1)
                    .costUsd(actualCostUsd)
                    .at(java.time.Instant.now())
                    .build();
            apiCostLedgerRepository.save(ledger);
        }

        log.debug("Recorded provider call: provider={}, op={}, duration={}ms, cost=${}",
                providerName, operation, durationMs, actualCostUsd);

        return saved;
    }

    public static boolean isJobCostOverrun(VideoJob job) {
        if (job == null || job.getCreditsCharged() == null || job.getCreditsCharged() <= 0) {
            return false;
        }
        BigDecimal chargedValueUsd = BigDecimal.valueOf(job.getCreditsCharged()).multiply(new BigDecimal("0.05"));
        BigDecimal actualCostUsd = job.getCostUsd() != null ? job.getCostUsd() : BigDecimal.ZERO;
        return actualCostUsd.compareTo(chargedValueUsd) > 0;
    }

    private static UUID resolveJobIdFromMdc() {
        String raw = MDC.get("jobId");
        if (raw == null || raw.isBlank() || "NONE".equalsIgnoreCase(raw)) {
            return null;
        }
        try {
            return UUID.fromString(raw);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }
}
