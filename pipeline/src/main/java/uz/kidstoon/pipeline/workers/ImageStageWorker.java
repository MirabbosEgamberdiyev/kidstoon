package uz.kidstoon.pipeline.workers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.billing.StageExecutionCoordinator;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.pipeline.config.RabbitMqTopologyConfig;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;
import uz.kidstoon.providers.model.VisionQcResult;
import uz.kidstoon.storage.model.StoredObjectMetadata;
import uz.kidstoon.storage.service.StorageService;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class ImageStageWorker {

    private final VideoJobRepository jobRepository;
    private final ScriptRepository scriptRepository;
    private final AssetRepository assetRepository;
    private final JobStageRunRepository stageRunRepository;
    private final ImageProvider imageProvider;
    private final LlmProvider llmProvider;
    private final StorageService storageService;
    private final JobStateMachine stateMachine;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final StageExecutionCoordinator executionCoordinator;

    @RabbitListener(queues = RabbitMqTopologyConfig.QUEUE_IMAGES, ackMode = "MANUAL")
    public void processImagesStage(
            StageExecutionEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Processing IMAGES stage for job: {}", event.getJobId());

        final String[] computedInputHash = {event.getInputHash()};
        try {
            transactionTemplate.executeWithoutResult(status -> {
                VideoJob job = jobRepository.findById(event.getJobId()).orElse(null);
                if (job == null || job.getStatus() == JobStatus.CANCELLED) {
                    return;
                }

                Script script = scriptRepository.findByJobId(job.getId()).stream().findFirst().orElse(null);
                if (script == null) {
                    return;
                }

                String inputHash = HashUtils.computeInputHash(job.getId(), StageType.IMAGES, script.getId());
                computedInputHash[0] = inputHash;
                if (stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                        job.getId(), StageType.IMAGES, inputHash, StageStatus.SUCCESS).isPresent()) {
                    log.info("Idempotent hit: Reusing previous successful IMAGES run for job {}", job.getId());
                    return;
                }
                JobStageRun run = JobStageRun.builder()
                        .job(job)
                        .stage(StageType.IMAGES)
                        .attempt(event.getAttempt())
                        .status(StageStatus.RUNNING)
                        .inputHash(inputHash)
                        .startedAt(Instant.now())
                        .build();
                stageRunRepository.save(run);

                try {
                    processImagesWork(job, script, run);
                } catch (Exception ex) {
                    if (ex instanceof RuntimeException re) {
                        throw re;
                    }
                    throw new IllegalStateException(ex.getMessage(), ex);
                }
            });

            channel.basicAck(deliveryTag, false);
            log.info("Successfully completed IMAGES stage for job {}", event.getJobId());

        } catch (Exception e) {
            log.error("Failed to execute IMAGES stage for job {}", event.getJobId(), e);
            if (executionCoordinator.handleFailure(event, computedInputHash[0], e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void processImagesWork(VideoJob job, Script script, JobStageRun run) throws Exception {
        BigDecimal totalCost = BigDecimal.ZERO;
            JsonNode rootNode = objectMapper.readTree(script.getJsonPayload());
            JsonNode scenesNode = rootNode.path("scenes");

            if (scenesNode.isArray()) {
                for (int i = 0; i < scenesNode.size(); i++) {
                    JsonNode sceneNode = scenesNode.get(i);
                    int sceneIndex = sceneNode.path("index").asInt(i + 1);
                    String imagePrompt = sceneNode.path("imagePromptEn").asText();

                    log.info("Generating master 16:9 image for scene {}/{}", sceneIndex, scenesNode.size());

                    byte[] finalImageBytes = null;
                    int maxQcAttempts = 3;
                    String lastQcFeedback = "Vision QC did not pass";

                    for (int qcAttempt = 1; qcAttempt <= maxQcAttempts; qcAttempt++) {
                        ImagePromptRequest request = ImagePromptRequest.builder()
                                .promptEn(imagePrompt)
                                .negativePromptEn(job.getStyle() != null ? job.getStyle().getNegativePrompt() : "")
                                .format(VideoFormat.LANDSCAPE_16_9)
                                .width(1920)
                                .height(1080)
                                .seed(1000L + sceneIndex * 100L + qcAttempt)
                                .build();

                        ImageGenerationResult result = imageProvider.generateImage(request);
                        totalCost = totalCost.add(result.getCostUsd() != null ? result.getCostUsd() : BigDecimal.ZERO);

                        // Vision QC Check (fail-closed: unsafe or failed images must never be accepted)
                        VisionQcResult qcResult = llmProvider.evaluateImageQuality(result.getImageBytes(), imagePrompt);
                        if (qcResult.isPassed() && qcResult.isKidSafe()) {
                            log.info("Scene {} image passed Vision QC with score {} on attempt {}", sceneIndex, qcResult.getScore(), qcAttempt);
                            finalImageBytes = result.getImageBytes();
                            break;
                        } else {
                            lastQcFeedback = qcResult.getFeedback();
                            log.warn("Scene {} image QC failed (score: {}, kidSafe: {}): {}. Retrying...",
                                    sceneIndex, qcResult.getScore(), qcResult.isKidSafe(), lastQcFeedback);
                        }
                    }

                    if (finalImageBytes == null) {
                        throw new KidsToonException(
                                ErrorCode.IMAGE_GENERATION_FAILED,
                                "Scene " + sceneIndex + " image failed Vision QC after " + maxQcAttempts + " attempts: " + lastQcFeedback
                        );
                    }

                    // Save image to S3 under tenant-scoped prefix
                    String s3Key = TenantStorageKeyResolver.buildKey(
                            job.getTenant().getId(),
                            "jobs/" + job.getId() + "/scenes",
                            "scene_" + sceneIndex + "_master.png"
                    );
                    StoredObjectMetadata metadata = storageService.uploadBytes(s3Key, finalImageBytes, "image/png");

                    // Save Asset record idempotently
                    if (assetRepository.findFirstByJobIdAndTypeAndSceneIndex(job.getId(), AssetType.SCENE_IMAGE, sceneIndex).isPresent()) {
                        continue;
                    }
                    Asset sceneAsset = Asset.builder()
                            .tenant(job.getTenant())
                            .job(job)
                            .type(AssetType.SCENE_IMAGE)
                            .sceneIndex(sceneIndex)
                            .format(VideoFormat.LANDSCAPE_16_9)
                            .s3Key(metadata.getS3Key())
                            .mime("image/png")
                            .sizeBytes(metadata.getSizeBytes())
                            .sha256(metadata.getSha256())
                            .width(1920)
                            .height(1080)
                            .provider(imageProvider.getProviderName())
                            .metadataJson(String.format("{\"sceneIndex\": %d}", sceneIndex))
                            .build();
                    assetRepository.save(sceneAsset);
                }
            }

            stateMachine.transition(job, JobStatus.IMAGES_READY);
            job.addCost(totalCost);
            jobRepository.save(job);

            run.setStatus(StageStatus.SUCCESS);
            run.setFinishedAt(Instant.now());
            run.setCostUsd(totalCost);
            run.setProvider(imageProvider.getProviderName());
            stageRunRepository.save(run);

            // Enqueue CLIPS stage
            outboxService.publish(
                    "VideoJob", job.getId().toString(), "StageExecutionEvent",
                    StageExecutionEvent.builder()
                            .jobId(job.getId())
                            .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                            .stage(StageType.CLIPS)
                            .attempt(1)
                            .inputHash(job.getId().toString())
                            .build()
            );

            outboxService.publish(
                    "VideoJob", job.getId().toString(), "JobStatusChangedEvent",
                    JobStatusChangedEvent.builder()
                            .jobId(job.getId())
                            .previousStatus(JobStatus.MUSIC_READY)
                            .newStatus(JobStatus.IMAGES_READY)
                            .message("Barcha sahnalar rasmlari tayyorlandi")
                            .messageCode("job.images.ready")
                            .progressPercent(60)
                            .build()
            );
    }
}
