package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.QuotaUsage;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.QuotaUsageRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Component
@RequiredArgsConstructor
public class QuotaResetJob {

    private final YouTubeAccountRepository accountRepository;
    private final QuotaUsageRepository quotaUsageRepository;
    private final DistributionTargetRepository targetRepository;
    private final OutboxService outboxService;

    private static final ZoneId PACIFIC_ZONE = ZoneId.of("America/Los_Angeles");

    /**
     * Resets YouTube API quota counters at Pacific midnight (00:00 PST/PDT).
     * Automatically unblocks QUEUED distribution targets.
     */
    @Scheduled(cron = "${kidstoon.scheduler.quota-reset-cron:0 0 0 * * ?}", zone = "America/Los_Angeles")
    @SchedulerLock(name = "QuotaResetJob", lockAtLeastFor = "PT5M", lockAtMostFor = "PT50M")
    @Transactional
    public void resetDailyQuota() {
        LocalDate todayPacific = LocalDate.now(PACIFIC_ZONE);
        log.info("Executing daily YouTube quota reset for Pacific date: {}", todayPacific);

        List<YouTubeAccount> accounts = accountRepository.findAll();
        Set<String> processedProjects = new HashSet<>();

        for (YouTubeAccount account : accounts) {
            String gcpProjectId = account.getGcpProjectId();
            if (gcpProjectId != null && !gcpProjectId.isBlank() && processedProjects.add(gcpProjectId)) {
                // Initialize today's quota usage record if not already present
                quotaUsageRepository.findByGcpProjectIdAndUsageDatePt(gcpProjectId, todayPacific)
                        .orElseGet(() -> quotaUsageRepository.save(QuotaUsage.builder()
                                .gcpProjectId(gcpProjectId)
                                .usageDatePt(todayPacific)
                                .unitsUsed(0)
                                .unitsLimit(10_000)
                                .build()));
                log.info("Initialized daily quota record for GCP project: {}", gcpProjectId);
            }
        }

        // Resume queued distribution targets
        List<DistributionTarget> queuedTargets = targetRepository.findByStatus(DistributionStatus.QUEUED);
        if (!queuedTargets.isEmpty()) {
            log.info("Found {} queued distribution targets to resume post-quota-reset", queuedTargets.size());
            for (DistributionTarget target : queuedTargets) {
                target.setStatus(DistributionStatus.PLANNED);
                targetRepository.save(target);

                outboxService.publishEvent(
                        "DistributionTriggerEvent",
                        target.getId().toString(),
                        DistributionTriggerEvent.builder()
                                .targetId(target.getId())
                                .jobId(target.getJob().getId())
                                .tenantId(target.getTenant().getId())
                                .channelId(target.getChannel().getId())
                                .format(target.getFormat())
                                .language(target.getLanguage())
                                .timestamp(Instant.now())
                                .build()
                );
            }
        }

        log.info("QuotaResetJob successfully completed for {} projects and {} queued targets",
                processedProjects.size(), queuedTargets.size());
    }
}
