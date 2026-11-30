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
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;
import uz.kidstoon.providers.video.VideoProvider;
import uz.kidstoon.storage.model.StoredObjectMetadata;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class ClipStageWorker {

    private final VideoJobRepository jobRepository;
    private final ScriptRepository scriptRepository;
    private final AssetRepository assetRepository;
    private final JobStageRunRepository stageRunRepository;
    private final VideoProvider videoProvider;
    private final StorageService storageService;
    private final JobStateMachine stateMachine;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final StageExecutionCoordinator executionCoordinator;

    @RabbitListener(
            queues = RabbitMqTopologyConfig.QUEUE_CLIPS,
            containerFactory = "heavyStageRabbitListenerContainerFactory",
            ackMode = "MANUAL"
    )
    public void processClipsStage(
            StageExecutionEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Processing CLIPS stage for job: {}", event.getJobId());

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

                String inputHash = HashUtils.computeInputHash(job.getId(), StageType.CLIPS, script.getId());
                computedInputHash[0] = inputHash;
                if (stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                        job.getId(), StageType.CLIPS, inputHash, StageStatus.SUCCESS).isPresent()) {
                    log.info("Idempotent hit: Reusing previous successful CLIPS run for job {}", job.getId());
                    return;
                }
                JobStageRun run = JobStageRun.builder()
                        .job(job)
                        .stage(StageType.CLIPS)
                        .attempt(event.getAttempt())
                        .status(StageStatus.RUNNING)
                        .inputHash(inputHash)
                        .startedAt(Instant.now())
                        .build();
                stageRunRepository.save(run);

                try {
                    processClipsWork(job, script, run);
                } catch (Exception ex) {
                    if (ex instanceof RuntimeException re) {
                        throw re;
                    }
                    throw new IllegalStateException(ex.getMessage(), ex);
                }
            });

            channel.basicAck(deliveryTag, false);
            log.info("Successfully completed CLIPS stage for job {}", event.getJobId());

        } catch (Exception e) {
            log.error("Failed to execute CLIPS stage for job {}", event.getJobId(), e);
            if (executionCoordinator.handleFailure(event, computedInputHash[0], e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void processClipsWork(VideoJob job, Script script, JobStageRun run) throws Exception {
        BigDecimal totalCost = BigDecimal.ZERO;
            JsonNode rootNode = objectMapper.readTree(script.getJsonPayload());
            JsonNode scenesNode = rootNode.path("scenes");

            if (scenesNode.isArray()) {
                for (int i = 0; i < scenesNode.size(); i++) {
                    JsonNode sceneNode = scenesNode.get(i);
                    int sceneIndex = sceneNode.path("index").asInt(i + 1);
                    double startSec = sceneNode.path("startSec").asDouble();
                    double endSec = sceneNode.path("endSec").asDouble();
                    int sceneDurationSec = (int) Math.max(1, Math.ceil(endSec - startSec));
                    String motionPrompt = sceneNode.path("motionPromptEn").asText();

                    log.info("Generating clip for scene {}/{} (duration: {}s)", sceneIndex, scenesNode.size(), sceneDurationSec);

                    // Fetch corresponding scene image asset
                    Optional<Asset> imageAssetOpt = assetRepository.findFirstByJobIdAndTypeAndSceneIndex(
                            job.getId(), AssetType.SCENE_IMAGE, sceneIndex
                    );

                    byte[] imageBytes = new byte[0];
                    if (imageAssetOpt.isPresent()) {
                        imageBytes = storageService.downloadBytes(imageAssetOpt.get().getS3Key());
                    }

                    VideoPromptRequest videoRequest = VideoPromptRequest.builder()
                            .sourceImageBytes(imageBytes)
                            .motionPromptEn(motionPrompt)
                            .negativePromptEn(job.getStyle() != null ? job.getStyle().getNegativePrompt() : "")
                            .durationSec(sceneDurationSec)
                            .width(1920)
                            .height(1080)
                            .build();

                    VideoGenerationResult result = videoProvider.generateVideoClip(videoRequest);
                    totalCost = totalCost.add(result.getCostUsd() != null ? result.getCostUsd() : BigDecimal.ZERO);

                    String s3Key = TenantStorageKeyResolver.buildKey(
                            job.getTenant().getId(),
                            "jobs/" + job.getId() + "/clips",
                            "scene_" + sceneIndex + ".mp4"
                    );
                    long sizeBytes = 0;
                    String sha256 = "";

                    if (result.getVideoBytes() != null && result.getVideoBytes().length > 0) {
                        StoredObjectMetadata metadata = storageService.uploadBytes(s3Key, result.getVideoBytes(), "video/mp4");
                        sizeBytes = metadata.getSizeBytes();
                        sha256 = metadata.getSha256();
                    } else {
                        // Ken Burns fallback: S3 key references the image asset directly for the render graph
                        s3Key = imageAssetOpt.map(Asset::getS3Key).orElse(s3Key);
                    }

                    String metadataJson = String.format(
                            "{\"sceneIndex\": %d, \"durationMs\": %d, \"fallbackKenBurns\": %b}",
                            sceneIndex, result.getDurationMs(), result.isFallbackKenBurns()
                    );

                    if (assetRepository.findFirstByJobIdAndTypeAndSceneIndex(job.getId(), AssetType.SCENE_CLIP, sceneIndex).isPresent()) {
                        continue;
                    }
                    Asset clipAsset = Asset.builder()
                            .tenant(job.getTenant())
                            .job(job)
                            .type(AssetType.SCENE_CLIP)
                            .sceneIndex(sceneIndex)
                            .s3Key(s3Key)
                            .mime("video/mp4")
                            .sizeBytes(sizeBytes)
                            .sha256(sha256.isBlank() ? "kenburns" : sha256)
                            .durationMs(result.getDurationMs())
                            .provider(videoProvider.getProviderName())
                            .metadataJson(metadataJson)
                            .build();
                    assetRepository.save(clipAsset);
                }
            }

            stateMachine.transition(job, JobStatus.CLIPS_READY);
            job.addCost(totalCost);
            jobRepository.save(job);

            run.setStatus(StageStatus.SUCCESS);
            run.setFinishedAt(Instant.now());
            run.setCostUsd(totalCost);
            run.setProvider(videoProvider.getProviderName());
            stageRunRepository.save(run);

            // Enqueue RENDER stage
            outboxService.publish(
                    "VideoJob", job.getId().toString(), "StageExecutionEvent",
                    StageExecutionEvent.builder()
                            .jobId(job.getId())
                            .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                            .stage(StageType.RENDER)
                            .attempt(1)
                            .inputHash(job.getId().toString())
                            .build()
            );

            outboxService.publish(
                    "VideoJob", job.getId().toString(), "JobStatusChangedEvent",
                    JobStatusChangedEvent.builder()
                            .jobId(job.getId())
                            .previousStatus(JobStatus.IMAGES_READY)
                            .newStatus(JobStatus.CLIPS_READY)
                            .message("Barcha sahnalar video kliplari generatsiya qilindi")
                            .messageCode("job.clips.ready")
                            .progressPercent(75)
                            .build()
            );
    }
}
