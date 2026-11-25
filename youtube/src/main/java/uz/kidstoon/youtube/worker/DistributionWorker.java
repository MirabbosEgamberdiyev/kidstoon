package uz.kidstoon.youtube.worker;

import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.messaging.PipelineQueues;
import uz.kidstoon.common.messaging.StageRetryDispatcher;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.billing.JobFailureService;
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

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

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
    private final CreditService creditService;
    private final JobFailureService jobFailureService;
    private final StageRetryDispatcher retryDispatcher;
    private final TransactionTemplate transactionTemplate;

    private record PreparedUpload(DistributionTarget target, String videoS3Key, int attempt, boolean alreadyTerminal) {}

    @RabbitListener(
            queues = PipelineQueues.QUEUE_DISTRIBUTION,
            containerFactory = "heavyStageRabbitListenerContainerFactory",
            ackMode = "MANUAL"
    )
    public void handleDistribution(
            DistributionTriggerEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Received DistributionTriggerEvent for target: {} (job: {})",
                event.getTargetId(), event.getJobId());

        int currentAttempt = 1;
        try {
            // 1. Short DB transaction: validate, increment attempt, and locate rendered S3 asset
            PreparedUpload prepared = transactionTemplate.execute(status -> prepareUpload(event));
            if (prepared == null) {
                channel.basicReject(deliveryTag, false);
                return;
            }
            currentAttempt = prepared.attempt();
            if (prepared.alreadyTerminal()) {
                channel.basicAck(deliveryTag, false);
                return;
            }

            // 2. External YouTube resumable upload OUTSIDE any DB transaction
            String youtubeVideoId = resumableUploader.uploadVideo(prepared.target(), prepared.videoS3Key());

            // 3. Persist youtubeVideoId immediately in its own committed transaction so post-upload errors cannot roll it back
            DistributionTarget afterUpload = transactionTemplate.execute(status -> {
                DistributionTarget persisted = loadTarget(event.getTargetId());
                persisted.setYoutubeVideoId(youtubeVideoId);
                if (persisted.getStatus() != DistributionStatus.PUBLISHED
                        && persisted.getStatus() != DistributionStatus.SCHEDULED) {
                    persisted.setStatus(DistributionStatus.UPLOADED);
                }
                return targetRepository.save(persisted);
            });

            // 4. External post-upload actions (thumbnail, captions, playlists) OUTSIDE DB transaction
            postUploadProcessor.processPostUpload(afterUpload != null ? afterUpload : prepared.target(), youtubeVideoId);

            // 5. Commit final target & job status BEFORE acking RabbitMQ message
            transactionTemplate.executeWithoutResult(status -> finalizeTargetSuccess(event.getTargetId(), youtubeVideoId));

            channel.basicAck(deliveryTag, false);

        } catch (KidsToonException e) {
            log.error("Distribution failed for target {}: [{}] {}", event.getTargetId(), e.getErrorCode(), e.getMessage());
            if (e.getErrorCode() == ErrorCode.YT_QUOTA_EXCEEDED) {
                transactionTemplate.executeWithoutResult(status -> markTargetQueued(event.getTargetId(), e.getMessage()));
                channel.basicAck(deliveryTag, false);
                return;
            }
            if (handleDistributionError(event, currentAttempt, e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        } catch (Exception e) {
            log.error("Unexpected error distributing target {}", event.getTargetId(), e);
            if (handleDistributionError(event, currentAttempt, e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private PreparedUpload prepareUpload(DistributionTriggerEvent event) {
        DistributionTarget target = loadTarget(event.getTargetId());
        if (target.getStatus() == DistributionStatus.PUBLISHED || target.getStatus() == DistributionStatus.SCHEDULED) {
            log.info("Target {} is already in terminal distribution status: {}", target.getId(), target.getStatus());
            return new PreparedUpload(target, null, Math.max(1, target.getAttempt()), true);
        }

        int attempt = target.getAttempt() + 1;
        target.setAttempt(attempt);
        targetRepository.save(target);

        antiDuplicationGuard.validateTarget(target);

        Asset videoAsset = assetRepository.findFirstByJobIdAndTypeAndFormatAndLanguage(
                        target.getJob().getId(), AssetType.RENDER, target.getFormat(), target.getLanguage()
                )
                .or(() -> assetRepository.findByJobIdAndType(target.getJob().getId(), AssetType.RENDER).stream().findFirst())
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Rendered video asset not found for target " + target.getId()));

        return new PreparedUpload(target, videoAsset.getS3Key(), attempt, false);
    }

    private void finalizeTargetSuccess(UUID targetId, String youtubeVideoId) {
        DistributionTarget target = loadTarget(targetId);
        target.setYoutubeVideoId(youtubeVideoId);
        target.setLastError(null);

        boolean isScheduled = target.getPublishAt() != null
                && target.getPublishAt().isAfter(Instant.now())
                && "private".equalsIgnoreCase(target.getPrivacyStatus());

        if (isScheduled) {
            target.setStatus(DistributionStatus.SCHEDULED);
            log.info("Video {} successfully scheduled for future publishing at {}", youtubeVideoId, target.getPublishAt());
        } else {
            target.setStatus(DistributionStatus.PUBLISHED);
            log.info("Video {} successfully published immediately to YouTube", youtubeVideoId);
        }
        targetRepository.save(target);
        updateJobStatusIfFinished(target.getJob().getId());
    }

    private boolean handleDistributionError(DistributionTriggerEvent event, int currentAttempt, Throwable error) {
        boolean canRetry = retryDispatcher.isRetryable(error) && currentAttempt < retryDispatcher.getMaxAttempts();
        if (canRetry) {
            transactionTemplate.executeWithoutResult(status -> markTargetQueued(event.getTargetId(), error.getMessage()));
            retryDispatcher.scheduleDistributionRetry(event, currentAttempt, error);
            return true;
        }

        transactionTemplate.executeWithoutResult(status -> {
            DistributionTarget target = targetRepository.findById(event.getTargetId()).orElse(null);
            if (target == null) {
                return;
            }
            target.setLastError(error.getMessage());
            target.setStatus(DistributionStatus.FAILED);
            targetRepository.save(target);
            updateJobStatusIfFinished(target.getJob().getId());
        });
        return false;
    }

    private void markTargetQueued(UUID targetId, String errorMessage) {
        targetRepository.findById(targetId).ifPresent(target -> {
            target.setLastError(errorMessage);
            target.setStatus(DistributionStatus.QUEUED);
            targetRepository.save(target);
        });
    }

    private DistributionTarget loadTarget(UUID targetId) {
        return targetRepository.findByIdWithAssociations(targetId)
                .or(() -> targetRepository.findById(targetId))
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Distribution target not found: " + targetId));
    }

    private void updateJobStatusIfFinished(UUID jobId) {
        VideoJob job = videoJobRepository.findByIdWithLock(jobId)
                .or(() -> videoJobRepository.findById(jobId))
                .orElse(null);
        if (job == null) {
            return;
        }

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
            jobFailureService.failAndRefund(
                    job.getId(),
                    StageType.DISTRIBUTION,
                    "YT_DISTRIBUTION_FAILED",
                    "All distribution targets failed"
            );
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
