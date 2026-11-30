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
import uz.kidstoon.domain.entity.CartoonCharacter;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.pipeline.config.RabbitMqTopologyConfig;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;
import uz.kidstoon.storage.model.StoredObjectMetadata;
import uz.kidstoon.storage.service.StorageService;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Slf4j
@Component
@RequiredArgsConstructor
public class CharacterStageWorker {

    private final VideoJobRepository jobRepository;
    private final ScriptRepository scriptRepository;
    private final AssetRepository assetRepository;
    private final CartoonCharacterRepository characterRepository;
    private final JobStageRunRepository stageRunRepository;
    private final ImageProvider imageProvider;
    private final StorageService storageService;
    private final JobStateMachine stateMachine;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final StageExecutionCoordinator executionCoordinator;

    @RabbitListener(queues = RabbitMqTopologyConfig.QUEUE_CHARACTERS, ackMode = "MANUAL")
    public void processCharactersStage(
            StageExecutionEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Processing CHARACTERS stage for job: {}", event.getJobId());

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

                String inputHash = HashUtils.computeInputHash(job.getId(), StageType.CHARACTERS, script.getId());
                computedInputHash[0] = inputHash;
                Optional<JobStageRun> existingRun = stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                        job.getId(), StageType.CHARACTERS, inputHash, StageStatus.SUCCESS);
                if (existingRun.isPresent()) {
                    log.info("Idempotent hit: Reusing previous successful CHARACTERS run for job {}", job.getId());
                    return;
                }
                JobStageRun run = JobStageRun.builder()
                        .job(job)
                        .stage(StageType.CHARACTERS)
                        .attempt(event.getAttempt())
                        .status(StageStatus.RUNNING)
                        .inputHash(inputHash)
                        .startedAt(Instant.now())
                        .build();
                stageRunRepository.save(run);

                try {
                    processCharactersWork(job, script, run, inputHash);
                } catch (Exception ex) {
                    if (ex instanceof RuntimeException re) {
                        throw re;
                    }
                    throw new IllegalStateException(ex.getMessage(), ex);
                }
            });

            channel.basicAck(deliveryTag, false);
            log.info("Successfully completed CHARACTERS stage for job {}", event.getJobId());

        } catch (Exception e) {
            log.error("Failed to execute CHARACTERS stage for job {}", event.getJobId(), e);
            if (executionCoordinator.handleFailure(event, computedInputHash[0], e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void processCharactersWork(VideoJob job, Script script, JobStageRun run, String inputHash) throws Exception {
        BigDecimal totalCost = BigDecimal.ZERO;
            JsonNode rootNode = objectMapper.readTree(script.getJsonPayload());
            JsonNode charactersNode = rootNode.path("characters");

            if (charactersNode.isArray()) {
                for (JsonNode charNode : charactersNode) {
                    String charName = charNode.path("name").asText();
                    String visualDesc = charNode.path("visualDescriptionEn").asText();

                    // Check if this character already exists in series with a reference asset
                    CartoonCharacter characterEntity = null;
                    if (job.getSeries() != null) {
                        List<CartoonCharacter> existingSeriesChars = characterRepository.findBySeriesId(job.getSeries().getId());
                        characterEntity = existingSeriesChars.stream()
                                .filter(c -> c.getName().equalsIgnoreCase(charName))
                                .findFirst()
                                .orElse(null);
                    }

                    if (characterEntity != null && characterEntity.getReferenceAsset() != null) {
                        log.info("Reusing existing character sheet asset for '{}' from series", charName);
                        continue;
                    }

                    // Generate new Character Sheet (turn-around: front, side, back on plain background)
                    String characterSheetPrompt = String.format(
                            "Character design sheet, model sheet of %s, showing front view, side view, back view, " +
                                    "three-quarter view, neutral standing pose, solid plain white background, 8k render, %s",
                            visualDesc,
                            job.getStyle() != null ? job.getStyle().getImageStyleSuffix() : ""
                    );

                    ImagePromptRequest imageRequest = ImagePromptRequest.builder()
                            .promptEn(characterSheetPrompt)
                            .negativePromptEn(job.getStyle() != null ? job.getStyle().getNegativePrompt() : "")
                            .width(1920)
                            .height(1080)
                            .seed(42L)
                            .build();

                    ImageGenerationResult imageResult = imageProvider.generateImage(imageRequest);
                    totalCost = totalCost.add(imageResult.getCostUsd() != null ? imageResult.getCostUsd() : BigDecimal.ZERO);

                    // Save to S3 under tenant-scoped prefix
                    String s3Key = TenantStorageKeyResolver.buildKey(
                            job.getTenant().getId(),
                            "jobs/" + job.getId() + "/characters",
                            charName.replaceAll("\\s+", "_") + "_sheet.png"
                    );
                    StoredObjectMetadata metadata = storageService.uploadBytes(s3Key, imageResult.getImageBytes(), "image/png");

                    // Save Asset record (with deterministic inputHash to prevent duplicates on retry)
                    String assetHash = HashUtils.computeInputHash(job.getId(), AssetType.CHARACTER_SHEET, charName);
                    Asset asset = assetRepository.findFirstByInputHash(assetHash).orElse(null);
                    if (asset == null) {
                        asset = Asset.builder()
                                .tenant(job.getTenant())
                                .job(job)
                                .type(AssetType.CHARACTER_SHEET)
                                .inputHash(assetHash)
                                .s3Key(metadata.getS3Key())
                                .mime("image/png")
                                .sizeBytes(metadata.getSizeBytes())
                                .sha256(metadata.getSha256())
                                .width(imageResult.getWidth())
                                .height(imageResult.getHeight())
                                .provider(imageProvider.getProviderName())
                                .metadataJson(String.format("{\"characterName\": \"%s\"}", charName))
                                .build();
                        asset = assetRepository.save(asset);
                    }

                    // Link or create character entity
                    if (characterEntity == null && job.getSeries() != null) {
                        characterEntity = CartoonCharacter.builder()
                                .tenant(job.getTenant())
                                .series(job.getSeries())
                                .name(charName)
                                .visualDescriptionEn(visualDesc)
                                .referenceAsset(asset)
                                .seed(42L)
                                .build();
                    } else if (characterEntity != null) {
                        characterEntity.setReferenceAsset(asset);
                    }
                    if (characterEntity != null) {
                        characterRepository.save(characterEntity);
                    }
                }
            }

            JobStatus prevStatus = job.getStatus();
            boolean readyForImages = stateMachine.completeParallelBranch(job, StageType.CHARACTERS);
            job.addCost(totalCost);
            jobRepository.save(job);

            run.setStatus(StageStatus.SUCCESS);
            run.setFinishedAt(Instant.now());
            run.setCostUsd(totalCost);
            run.setProvider(imageProvider.getProviderName());
            stageRunRepository.save(run);

            if (readyForImages) {
                outboxService.publish(
                        "VideoJob", job.getId().toString(), "StageExecutionEvent",
                        StageExecutionEvent.builder()
                                .jobId(job.getId())
                                .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                                .stage(StageType.IMAGES)
                                .attempt(1)
                                .inputHash(inputHash)
                                .build()
                );
            }

            outboxService.publish(
                    "VideoJob", job.getId().toString(), "JobStatusChangedEvent",
                    JobStatusChangedEvent.builder()
                            .jobId(job.getId())
                            .previousStatus(prevStatus)
                            .newStatus(job.getStatus())
                            .message(readyForImages
                                    ? "Qahramonlar va musiqa tayyorlandi"
                                    : "Qahramonlar ko‘rinishi tayyorlandi")
                            .messageCode(readyForImages ? "job.character.ready" : "job.character.waiting")
                            .progressPercent(readyForImages ? 45 : 30)
                            .build()
            );
    }
}
