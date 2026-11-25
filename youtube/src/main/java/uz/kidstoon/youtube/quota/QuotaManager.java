package uz.kidstoon.youtube.quota;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.util.TimeUtils;
import uz.kidstoon.domain.entity.QuotaUsage;
import uz.kidstoon.domain.repository.QuotaUsageRepository;
import uz.kidstoon.youtube.config.YouTubeProperties;

import java.time.LocalDate;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class QuotaManager {

    private final QuotaUsageRepository quotaUsageRepository;
    private final YouTubeProperties properties;

    /**
     * Atomically checks and reserves quota units for a specific API method call under pessimistic write lock.
     * Returns true if quota is reserved, false if reservation would exceed the project daily limit.
     */
    @Transactional(isolation = Isolation.READ_COMMITTED)
    public boolean reserveQuota(String gcpProjectId, String apiMethod) {
        int cost = getMethodCost(apiMethod);
        LocalDate todayPt = TimeUtils.getPacificToday();
        int dailyLimit = properties.getQuota().getDailyLimitPerProject();

        quotaUsageRepository.insertIfAbsent(UUID.randomUUID(), gcpProjectId, todayPt, dailyLimit);

        QuotaUsage quotaUsage = quotaUsageRepository.findByProjectIdAndDateWithLock(gcpProjectId, todayPt)
                .orElseGet(() -> {
                    QuotaUsage created = QuotaUsage.builder()
                            .gcpProjectId(gcpProjectId)
                            .usageDatePt(todayPt)
                            .unitsUsed(0)
                            .unitsLimit(dailyLimit)
                            .build();
                    return quotaUsageRepository.save(created);
                });

        if (!quotaUsage.canConsume(cost)) {
            log.warn("Quota exceeded for project {}: used={}/{}, requested cost={}",
                    gcpProjectId, quotaUsage.getUnitsUsed(), quotaUsage.getUnitsLimit(), cost);
            return false;
        }

        quotaUsage.consume(cost);
        quotaUsageRepository.save(quotaUsage);
        log.info("Quota reserved: project={}, method={}, cost={}, remaining={}",
                gcpProjectId, apiMethod, cost, quotaUsage.getUnitsLimit() - quotaUsage.getUnitsUsed());
        return true;
    }

    /**
     * Refunds reserved quota if the call was cancelled or aborted before calling YouTube.
     */
    @Transactional(isolation = Isolation.REPEATABLE_READ)
    public void releaseQuota(String gcpProjectId, String apiMethod) {
        int cost = getMethodCost(apiMethod);
        LocalDate todayPt = TimeUtils.getPacificToday();

        quotaUsageRepository.findByProjectIdAndDateWithLock(gcpProjectId, todayPt).ifPresent(quotaUsage -> {
            int newUsed = Math.max(0, quotaUsage.getUnitsUsed() - cost);
            quotaUsage.setUnitsUsed(newUsed);
            quotaUsageRepository.save(quotaUsage);
            log.info("Released quota: project={}, method={}, refunded={}", gcpProjectId, apiMethod, cost);
        });
    }

    /**
     * Reads current quota status without pessimistic lock.
     */
    @Transactional(readOnly = true)
    public int getRemainingQuota(String gcpProjectId) {
        LocalDate todayPt = TimeUtils.getPacificToday();
        return quotaUsageRepository.findByGcpProjectIdAndUsageDatePt(gcpProjectId, todayPt)
                .map(q -> Math.max(0, q.getUnitsLimit() - q.getUnitsUsed()))
                .orElse(properties.getQuota().getDailyLimitPerProject());
    }

    public int getMethodCost(String apiMethod) {
        return properties.getQuota().getMethodCosts().getOrDefault(apiMethod, 50);
    }
}
