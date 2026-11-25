package uz.kidstoon.youtube.worker;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.youtube.guard.AntiDuplicationGuard;
import uz.kidstoon.youtube.upload.PostUploadProcessor;
import uz.kidstoon.youtube.upload.ResumableUploader;

import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DistributionWorker {

    private final DistributionTargetRepository targetRepository;
    private final VideoJobRepository videoJobRepository;
    private final AssetRepository assetRepository;
    private final AntiDuplicationGuard antiDuplicationGuard;
    private final ResumableUploader resumableUploader;
    private final PostUploadProcessor postUploadProcessor;
    private final JobStateMachine jobStateMachine;
    private final OutboxService outboxService;
    private final uz.kidstoon.domain.billing.CreditService creditService;

    @RabbitListener(queues = "pipeline.distribution")
    @Transactional
    public void handleDistribution(DistributionTriggerEvent event) {
        log.info("Received DistributionTriggerEvent for target: {} (job: {})",
                event.getTargetId(), event.getJobId());

        DistributionTarget target = targetRepository.findById(event.getTargetId())
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Distribution target not found: " + event.getTargetId()));

        // Idempotency: skip if already published or scheduled
        if (target.getStatus() == DistributionStatus.PUBLISHED || target.getStatus() == DistributionStatus.SCHEDULED) {
            log.info("Target {} is already in terminal distribution status: {}", target.getId(), target.getStatus());
            return;
        }

        try {
            target.setAttempt(target.getAttempt() + 1);

            // 1. Validate anti-duplication guard
            antiDuplicationGuard.validateTarget(target);

            // 2. Locate rendered video asset
            Asset videoAsset = assetRepository.findFirstByJobIdAndTypeAndFormatAndLanguage(
                    target.getJob().getId(), AssetType.RENDER, target.getFormat(), target.getLanguage()
            ).or(() -> assetRepository.findByJobIdAndType(target.getJob().getId(), AssetType.RENDER).stream().findFirst())
            .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND,
                    "Rendered video asset not found for target " + target.getId()));

            // 3. Perform Resumable Upload
            String youtubeVideoId = resumableUploader.uploadVideo(target, videoAsset.getS3Key());

            // 4. Perform Post-Upload Processing (thumbnail, captions, playlists)
            postUploadProcessor.processPostUpload(target, youtubeVideoId);

            // 5. Update Target Status
            boolean isScheduled = target.getPublishAt() != null
                    && target.getPublishAt().isAfter(Instant.now())
                    && "private".equalsIgnoreCase(target.getPrivacyStatus());

            if (isScheduled) {
                target.setStatus(DistributionStatus.SCHEDULED);
                log.info("Video {} successfully scheduled for future publishing at {}",
                        youtubeVideoId, target.getPublishAt());
            } else {
                target.setStatus(DistributionStatus.PUBLISHED);
                log.info("Video {} successfully published immediately to YouTube", youtubeVideoId);
            }
            targetRepository.save(target);

            // 6. Check overall job completion
            updateJobStatusIfFinished(target.getJob());

        } catch (KidsToonException e) {
            log.error("Distribution failed for target {}: [{}] {}", target.getId(), e.getErrorCode(), e.getMessage());
            target.setLastError(e.getMessage());
            if (e.getErrorCode() != ErrorCode.YT_QUOTA_EXCEEDED) {
                target.setStatus(DistributionStatus.FAILED);
            } else {
                target.setStatus(DistributionStatus.QUEUED);
            }
            targetRepository.save(target);
            updateJobStatusIfFinished(target.getJob());
            throw e;
        } catch (Exception e) {
            log.error("Unexpected error distributing target {}", target.getId(), e);
            target.setLastError(e.getMessage());
            target.setStatus(DistributionStatus.FAILED);
            targetRepository.save(target);
            updateJobStatusIfFinished(target.getJob());
            throw new KidsToonException(ErrorCode.STORAGE_OPERATION_FAILED, "Distribution worker error: " + e.getMessage(), e);
        }
    }

    private void updateJobStatusIfFinished(VideoJob job) {
        List<DistributionTarget> targets = targetRepository.findByJobId(job.getId());
        if (targets.isEmpty()) {
            return;
        }

        boolean allDone = targets.stream().allMatch(t ->
                t.getStatus() == DistributionStatus.PUBLISHED
                        || t.getStatus() == DistributionStatus.SCHEDULED
                        || t.getStatus() == DistributionStatus.FAILED
        );

        if (!allDone) {
            return;
        }

        boolean anyFailed = targets.stream().anyMatch(t -> t.getStatus() == DistributionStatus.FAILED);
        boolean allFailed = targets.stream().allMatch(t -> t.getStatus() == DistributionStatus.FAILED);

        if (allFailed) {
            if (jobStateMachine.canTransition(job.getStatus(), JobStatus.FAILED)) {
                jobStateMachine.transition(job, JobStatus.FAILED);
                if (job.getCreditsReserved() != null && job.getCreditsReserved() > 0 && job.getTenant() != null) {
                    creditService.refundCredits(job.getTenant().getId(), job.getId(), job.getCreditsReserved(), "All distribution targets failed");
                    job.setCreditsReserved(0L);
                    job.setCreditsCharged(0L);
                }
                videoJobRepository.save(job);
                log.warn("All distribution targets failed for job {}. Job marked FAILED and credits refunded.", job.getId());
            }
        } else if (anyFailed) {
            if (jobStateMachine.canTransition(job.getStatus(), JobStatus.PARTIALLY_COMPLETED)) {
                jobStateMachine.transition(job, JobStatus.PARTIALLY_COMPLETED);
                if (job.getCreditsReserved() != null && job.getCreditsReserved() > 0 && job.getTenant() != null) {
                    creditService.captureCredits(job.getTenant().getId(), job.getId(), job.getCreditsReserved());
                    job.setCreditsCharged(job.getCreditsReserved());
                }
                videoJobRepository.save(job);
                log.info("Some distribution targets succeeded for job {}. Job marked PARTIALLY_COMPLETED and credits captured.", job.getId());
            }
        } else {
            if (jobStateMachine.canTransition(job.getStatus(), JobStatus.COMPLETED)) {
                jobStateMachine.transition(job, JobStatus.COMPLETED);
                if (job.getCreditsReserved() != null && job.getCreditsReserved() > 0 && job.getTenant() != null) {
                    creditService.captureCredits(job.getTenant().getId(), job.getId(), job.getCreditsReserved());
                    job.setCreditsCharged(job.getCreditsReserved());
                }
                videoJobRepository.save(job);
                log.info("All distribution targets succeeded for job {}. Job marked COMPLETED and credits captured.", job.getId());
            }
        }
    }
}
