package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.youtube.management.ChannelManagementService;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class ScheduledPublishJob {

    private final DistributionTargetRepository targetRepository;
    private final VideoJobRepository videoJobRepository;
    private final ChannelManagementService channelManagementService;
    private final OutboxService outboxService;
    private final JobStateMachine jobStateMachine;

    @Scheduled(fixedRateString = "${kidstoon.scheduler.publish-poll-ms:60000}")
    @SchedulerLock(name = "ScheduledPublishJob", lockAtLeastFor = "PT20S", lockAtMostFor = "PT10M")
    @Transactional
    public void publishScheduledVideos() {
        Instant now = Instant.now();
        List<DistributionTarget> dueTargets = targetRepository.findReadyForScheduledPublish(now);

        if (dueTargets.isEmpty()) {
            return;
        }

        log.info("Found {} scheduled distribution targets due for publishing at {}", dueTargets.size(), now);

        for (DistributionTarget target : dueTargets) {
            int claimed = targetRepository.claimTargetStatus(
                    target.getId(), DistributionStatus.SCHEDULED, DistributionStatus.UPLOADING);
            if (claimed == 0) {
                log.debug("Target {} was already claimed by another scheduler worker; skipping", target.getId());
                continue;
            }
            try {
                if (target.getYoutubeVideoId() != null && !target.getYoutubeVideoId().isBlank()) {
                    // Video is already uploaded as private; flip privacy status to public
                    log.info("Setting YouTube video {} to public for target {}",
                            target.getYoutubeVideoId(), target.getId());

                    channelManagementService.updateVideoMetadata(
                            target.getId(),
                            null,
                            null,
                            null,
                            null,
                            "public"
                    );

                    target.setStatus(DistributionStatus.PUBLISHED);
                    targetRepository.save(target);
                } else {
                    // Video not yet uploaded; trigger distribution worker to upload and publish
                    log.info("Triggering distribution upload for scheduled target {}", target.getId());
                    target.setStatus(DistributionStatus.QUEUED);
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

                checkAndCompleteJob(target.getJob());

            } catch (Exception e) {
                log.error("Failed to publish scheduled target {}: {}", target.getId(), e.getMessage(), e);
                target.setStatus(DistributionStatus.SCHEDULED);
                target.setLastError(e.getMessage());
                targetRepository.save(target);
            }
        }
    }

    private void checkAndCompleteJob(VideoJob job) {
        List<DistributionTarget> targets = targetRepository.findByJobId(job.getId());
        boolean allPublished = targets.stream().allMatch(t ->
                t.getStatus() == DistributionStatus.PUBLISHED || t.getStatus() == DistributionStatus.FAILED
        );

        if (allPublished && jobStateMachine.canTransition(job.getStatus(), JobStatus.COMPLETED)) {
            jobStateMachine.transition(job, JobStatus.COMPLETED);
            videoJobRepository.save(job);
            log.info("Job {} completed following scheduled publish", job.getId());
        }
    }
}
