package uz.kidstoon.pipeline.workers;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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
import uz.kidstoon.providers.model.MusicGenerationResult;
import uz.kidstoon.providers.model.MusicPromptRequest;
import uz.kidstoon.providers.music.MusicProvider;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;
import uz.kidstoon.storage.model.StoredObjectMetadata;
import uz.kidstoon.storage.service.StorageService;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class MusicStageWorker {

    private final VideoJobRepository jobRepository;
    private final ScriptRepository scriptRepository;
    private final AssetRepository assetRepository;
    private final JobStageRunRepository stageRunRepository;
    private final MusicProvider musicProvider;
    private final StorageService storageService;
    private final JobStateMachine stateMachine;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final StageExecutionCoordinator executionCoordinator;

    @RabbitListener(queues = RabbitMqTopologyConfig.QUEUE_MUSIC, ackMode = "MANUAL")
    public void processMusicStage(
            StageExecutionEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Processing MUSIC stage for job: {}", event.getJobId());

        final String[] computedInputHash = {event.getInputHash()};
        try {
            transactionTemplate.executeWithoutResult(status -> {
                VideoJob job = jobRepository.findByIdWithLock(event.getJobId())
                        .or(() -> jobRepository.findById(event.getJobId()))
                        .orElse(null);
                if (job == null || job.getStatus() == JobStatus.CANCELLED) {
                    return;
                }

                Script script = scriptRepository.findByJobId(job.getId()).stream().findFirst().orElse(null);
                if (script == null) {
                    log.error("No script found for job {}", job.getId());
                    return;
                }

                String inputHash = HashUtils.computeInputHash(job.getId(), StageType.MUSIC, script.getId());
                computedInputHash[0] = inputHash;
                Optional<JobStageRun> existingRun = stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                        job.getId(), StageType.MUSIC, inputHash, StageStatus.SUCCESS);
                if (existingRun.isPresent()) {
                    log.info("Idempotent hit: Reusing previous successful MUSIC run for job {}", job.getId());
                    return;
                }
                JobStageRun run = JobStageRun.builder()
                        .job(job)
                        .stage(StageType.MUSIC)
                        .attempt(event.getAttempt())
                        .status(StageStatus.RUNNING)
                        .inputHash(inputHash)
                        .startedAt(Instant.now())
                        .build();
                stageRunRepository.save(run);

                try {
                    processMusicWork(job, script, run, inputHash);
                } catch (Exception ex) {
                    if (ex instanceof RuntimeException re) {
                        throw re;
                    }
                    throw new IllegalStateException(ex.getMessage(), ex);
                }
            });

            channel.basicAck(deliveryTag, false);
            log.info("Successfully completed MUSIC stage for job {}", event.getJobId());

        } catch (Exception e) {
            log.error("Failed to execute MUSIC stage for job {}", event.getJobId(), e);
            if (executionCoordinator.handleFailure(event, computedInputHash[0], e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void processMusicWork(VideoJob job, Script script, JobStageRun run, String inputHash) throws Exception {
            JsonNode rootNode = objectMapper.readTree(script.getJsonPayload());
            JsonNode songNode = rootNode.path("song");

            String lyrics = songNode.path("lyrics").asText();
            String musicStyle = songNode.path("musicStyleEn").asText("Happy toddler nursery rhyme");
            int bpm = songNode.path("bpm").asInt(115);
            String key = songNode.path("key").asText("C Major");

            MusicPromptRequest musicRequest = MusicPromptRequest.builder()
                    .lyrics(lyrics)
                    .musicStyleEn(musicStyle)
                    .targetDurationSec(job.getDurationSec())
                    .bpm(bpm)
                    .key(key)
                    .build();

            MusicGenerationResult result = musicProvider.generateMusic(musicRequest);

            // Rescale scene timings if actual audio duration differs from planned duration
            long actualMs = result.getActualDurationMs();
            double actualSec = actualMs / 1000.0;
            double plannedSec = job.getDurationSec();

            if (Math.abs(actualSec - plannedSec) > 1.0 && actualSec > 5.0) {
                log.info("Rescaling scene timings: planned={}s, actual={}s", plannedSec, actualSec);
                rescaleSceneTimings(rootNode, plannedSec, actualSec);
                script.setJsonPayload(objectMapper.writeValueAsString(rootNode));
                scriptRepository.save(script);
                job.setDurationSec((int) Math.round(actualSec));
            }

            // Save audio to S3 under tenant-scoped prefix
            String s3Key = TenantStorageKeyResolver.buildKey(
                    job.getTenant().getId(),
                    "jobs/" + job.getId() + "/audio",
                    "music_master.wav"
            );
            StoredObjectMetadata metadata = storageService.uploadBytes(s3Key, result.getAudioBytes(), result.getMimeType());

            Asset musicAsset = assetRepository.findByJobIdAndType(job.getId(), AssetType.MUSIC)
                    .stream()
                    .findFirst()
                    .orElseGet(() -> assetRepository.save(Asset.builder()
                            .tenant(job.getTenant())
                            .job(job)
                            .type(AssetType.MUSIC)
                            .inputHash(inputHash)
                            .s3Key(metadata.getS3Key())
                            .mime(result.getMimeType())
                            .sizeBytes(metadata.getSizeBytes())
                            .sha256(metadata.getSha256())
                            .durationMs(actualMs)
                            .provider(musicProvider.getProviderName())
                            .metadataJson(String.format("{\"bpm\": %d, \"key\": \"%s\"}", bpm, key))
                            .build()));

            JobStatus prevStatus = job.getStatus();
            boolean readyForImages = stateMachine.completeParallelBranch(job, StageType.MUSIC);
            job.addCost(result.getCostUsd() != null ? result.getCostUsd() : BigDecimal.ZERO);
            jobRepository.save(job);

            run.setStatus(StageStatus.SUCCESS);
            run.setFinishedAt(Instant.now());
            run.setCostUsd(result.getCostUsd());
            run.setOutputRef(musicAsset.getId().toString());
            run.setProvider(musicProvider.getProviderName());
            stageRunRepository.save(run);

            // Enqueue IMAGES stage only once both CHARACTERS and MUSIC have finished
            if (readyForImages) {
                outboxService.publish(
                        "VideoJob", job.getId().toString(), "StageExecutionEvent",
                        StageExecutionEvent.builder()
                                .jobId(job.getId())
                                .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                                .stage(StageType.IMAGES)
                                .attempt(1)
                                .inputHash(musicAsset.getId().toString())
                                .build()
                );
            }

            outboxService.publish(
                    "VideoJob", job.getId().toString(), "JobStatusChangedEvent",
                    JobStatusChangedEvent.builder()
                            .jobId(job.getId())
                            .previousStatus(prevStatus)
                            .newStatus(job.getStatus())
                            .message(readyForImages ? "Musiqa va qo‘shiq tayyorlandi" : "Musiqa tayyorlandi, qahramonlar kutilmoqda")
                            .messageCode(readyForImages ? "job.music.ready" : "job.music.waiting")
                            .progressPercent(readyForImages ? 45 : 30)
                            .build()
            );
    }

    private void rescaleSceneTimings(JsonNode rootNode, double plannedSec, double actualSec) {
        double ratio = actualSec / plannedSec;
        JsonNode scenesNode = rootNode.path("scenes");
        if (scenesNode.isArray()) {
            ArrayNode scenesArray = (ArrayNode) scenesNode;
            for (int i = 0; i < scenesArray.size(); i++) {
                ObjectNode scene = (ObjectNode) scenesArray.get(i);
                double originalStart = scene.path("startSec").asDouble();
                double originalEnd = scene.path("endSec").asDouble();

                scene.put("startSec", Math.round((originalStart * ratio) * 100.0) / 100.0);
                scene.put("endSec", Math.round((originalEnd * ratio) * 100.0) / 100.0);
            }
        }
    }
}
