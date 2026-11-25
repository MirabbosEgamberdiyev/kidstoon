package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.domain.billing.JobFailureService;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class StuckJobWatchdog {

    private final VideoJobRepository videoJobRepository;
    private final JobStageRunRepository stageRunRepository;
    private final OutboxService outboxService;
    private final JobFailureService jobFailureService;

    private static final Duration STUCK_THRESHOLD = Duration.ofMinutes(30);
    private static final int MAX_STAGE_ATTEMPTS = 3;

    @Scheduled(fixedDelayString = "${kidstoon.scheduler.watchdog-ms:300000}")
    @SchedulerLock(name = "StuckJobWatchdog", lockAtLeastFor = "PT1M", lockAtMostFor = "PT4M")
    @Transactional
    public void detectAndRecoverStuckJobs() {
        Instant threshold = Instant.now().minus(STUCK_THRESHOLD);
        List<VideoJob> stuckJobs = videoJobRepository.findStuckJobs(threshold);

        if (stuckJobs.isEmpty()) {
            return;
        }

        log.warn("StuckJobWatchdog detected {} jobs with no activity for > {} minutes",
                stuckJobs.size(), STUCK_THRESHOLD.toMinutes());

        for (VideoJob job : stuckJobs) {
            handleStuckJob(job);
        }
    }

    private void handleStuckJob(VideoJob job) {
        log.warn("Inspecting stuck job {} in status {}", job.getId(), job.getStatus());

        List<JobStageRun> stageRuns = stageRunRepository.findByJobIdOrderByStartedAtDesc(job.getId());
        JobStageRun latestRun = stageRuns.isEmpty() ? null : stageRuns.get(0);

        if (latestRun != null && latestRun.getStatus() == StageStatus.RUNNING) {
            int nextAttempt = latestRun.getAttempt() + 1;
            if (nextAttempt <= MAX_STAGE_ATTEMPTS) {
                log.info("Retrying stuck stage {} for job {} (attempt {}/{})",
                        latestRun.getStage(), job.getId(), nextAttempt, MAX_STAGE_ATTEMPTS);

                latestRun.setStatus(StageStatus.FAILED);
                latestRun.setErrorMessage("Watchdog timeout: stage execution exceeded 30 minutes");
                latestRun.setFinishedAt(Instant.now());
                stageRunRepository.save(latestRun);

                // Publish retry event
                outboxService.publishEvent(
                        "StageExecutionEvent",
                        job.getId().toString(),
                        StageExecutionEvent.builder()
                                .jobId(job.getId())
                                .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                                .stage(latestRun.getStage())
                                .attempt(nextAttempt)
                                .inputHash(latestRun.getInputHash())
                                .timestamp(Instant.now())
                                .build()
                );
                return;
            }
        }

        // Job exceeded retry attempts or is stuck in an unrecoverable state -> fail and refund reserved credits
        var failedStage = latestRun != null ? latestRun.getStage() : job.getCurrentStage();
        jobFailureService.failAndRefund(
                job.getId(),
                failedStage,
                "WATCHDOG_TIMEOUT",
                "Watchdog: Job stuck in status " + job.getStatus() + " with no progress for > 30 mins"
        );
    }
}
