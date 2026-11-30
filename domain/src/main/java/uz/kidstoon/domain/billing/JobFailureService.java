package uz.kidstoon.domain.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Central coordinator for permanent stage/job failures: records failed stage runs in an
 * isolated transaction, transitions VideoJob to FAILED, refunds reserved credits idempotently,
 * emits an outbox SSE status update, and creates an owner notification.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class JobFailureService {

    private final VideoJobRepository videoJobRepository;
    private final JobStageRunRepository stageRunRepository;
    private final JobStateMachine jobStateMachine;
    private final CreditService creditService;
    private final OutboxService outboxService;
    private final NotificationRepository notificationRepository;
    private final ObjectMapper objectMapper;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordStageFailure(
            UUID jobId,
            StageType stage,
            int attempt,
            String inputHash,
            String errorCode,
            String errorMessage
    ) {
        if (jobId == null || stage == null) {
            return;
        }
        VideoJob job = videoJobRepository.findById(jobId).orElse(null);
        if (job == null) {
            return;
        }

        JobStageRun failedRun = JobStageRun.builder()
                .job(job)
                .stage(stage)
                .attempt(Math.max(1, attempt))
                .status(StageStatus.FAILED)
                .startedAt(Instant.now())
                .finishedAt(Instant.now())
                .inputHash(inputHash != null && !inputHash.isBlank()
                        ? inputHash
                        : HashUtils.computeInputHash(jobId, stage, attempt))
                .errorCode(errorCode)
                .errorMessage(errorMessage)
                .build();
        stageRunRepository.save(failedRun);
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public VideoJob failAndRefund(UUID jobId, StageType failedStage, String errorCode, String reason) {
        if (jobId == null) {
            return null;
        }

        VideoJob job = videoJobRepository.findByIdWithLock(jobId)
                .or(() -> videoJobRepository.findById(jobId))
                .orElse(null);
        if (job == null) {
            return null;
        }

        if (job.getStatus() == JobStatus.CANCELLED || job.getStatus() == JobStatus.COMPLETED) {
            log.info("Skipping failAndRefund for job {} already in terminal status {}", jobId, job.getStatus());
            return job;
        }

        boolean alreadyFailed = job.getStatus() == JobStatus.FAILED;
        JobStatus previousStatus = job.getStatus();
        if (!alreadyFailed) {
            if (jobStateMachine.canTransition(previousStatus, JobStatus.FAILED)) {
                jobStateMachine.transition(job, JobStatus.FAILED);
            } else {
                job.setStatus(JobStatus.FAILED);
            }
        }
        if (failedStage != null) {
            job.setCurrentStage(failedStage);
        }
        job.setErrorCode(errorCode);
        job.setErrorMessage(reason);

        if (job.getCreditsReserved() != null && job.getCreditsReserved() > 0 && job.getTenant() != null) {
            long amountToRefund = job.getCreditsReserved();
            creditService.refundCredits(
                    job.getTenant().getId(),
                    job.getId(),
                    amountToRefund,
                    reason != null ? reason : "Job failed"
            );
            job.setCreditsReserved(0L);
            job.setCreditsCharged(0L);
        }

        VideoJob saved = videoJobRepository.save(job);

        if (!alreadyFailed) {
            outboxService.publish(
                    "VideoJob",
                    saved.getId().toString(),
                    "JobStatusChangedEvent",
                    JobStatusChangedEvent.builder()
                            .jobId(saved.getId())
                            .previousStatus(previousStatus)
                            .newStatus(JobStatus.FAILED)
                            .message(reason != null ? reason : "Video yaratishda xatolik yuz berdi")
                            .messageCode(reason != null ? null : "job.failed.default")
                            .progressPercent(0)
                            .build()
            );

            if (saved.getCreatedBy() != null && saved.getTenant() != null) {
                notificationRepository.save(Notification.builder()
                        .tenant(saved.getTenant())
                        .user(saved.getCreatedBy())
                        .type("WATCHDOG_TIMEOUT".equals(errorCode) ? "JOB_STUCK_FAILED" : "JOB_FAILED")
                        .payloadJson(serializeNotificationPayload(saved, failedStage, errorCode, reason))
                        .build());
            }
        }

        log.error("Job {} permanently marked FAILED at stage {} (errorCode={}): {}",
                saved.getId(), failedStage, errorCode, reason);
        return saved;
    }

    private String serializeNotificationPayload(VideoJob job, StageType failedStage, String errorCode, String reason) {
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("jobId", job.getId().toString());
        payload.put("title", job.getTopic() != null ? job.getTopic() : "");
        if (failedStage != null) {
            payload.put("stage", failedStage.name());
        }
        if (errorCode != null) {
            payload.put("errorCode", errorCode);
        }
        payload.put("reason", reason != null ? reason : "Job failed");
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            return "{\"jobId\":\"" + job.getId() + "\",\"reason\":\"Job failed\"}";
        }
    }
}
