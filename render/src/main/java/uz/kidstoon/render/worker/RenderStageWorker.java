package uz.kidstoon.render.worker;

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
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.events.JobStatusChangedEvent;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.PipelineQueues;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.billing.StageExecutionCoordinator;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.render.ffmpeg.FFmpegCommandBuilder;
import uz.kidstoon.render.ffmpeg.ProcessExecutor;
import uz.kidstoon.render.ffprobe.FFprobeVerifier;
import uz.kidstoon.render.subtitles.SubtitleGenerator;
import uz.kidstoon.storage.model.StoredObjectMetadata;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;

import jakarta.annotation.PostConstruct;
import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

@Slf4j
@Component
@org.springframework.context.annotation.Profile({"render", "local", "test"})
@RequiredArgsConstructor
public class RenderStageWorker {

    private final VideoJobRepository jobRepository;
    private final ScriptRepository scriptRepository;
    private final AssetRepository assetRepository;
    private final DistributionTargetRepository targetRepository;
    private final JobStageRunRepository stageRunRepository;
    private final FFmpegCommandBuilder commandBuilder;
    private final ProcessExecutor processExecutor;
    private final FFprobeVerifier ffprobeVerifier;
    private final SubtitleGenerator subtitleGenerator;
    private final StorageService storageService;
    private final JobStateMachine stateMachine;
    private final OutboxService outboxService;
    private final ObjectMapper objectMapper;
    private final TransactionTemplate transactionTemplate;
    private final StageExecutionCoordinator executionCoordinator;

    private static final Duration ORPHAN_TEMP_MAX_AGE = Duration.ofHours(2);

    @PostConstruct
    void cleanupOrphanedRenderDirectories() {
        Path tempRoot = Path.of(System.getProperty("java.io.tmpdir"));
        Instant cutoff = Instant.now().minus(ORPHAN_TEMP_MAX_AGE);
        try (Stream<Path> entries = Files.list(tempRoot)) {
            entries.filter(Files::isDirectory)
                    .filter(p -> p.getFileName().toString().startsWith("kidstoon_render_"))
                    .forEach(dir -> {
                        try {
                            FileTime modified = Files.getLastModifiedTime(dir);
                            if (modified.toInstant().isBefore(cutoff)) {
                                deleteDirectoryQuietly(dir);
                                log.info("Cleaned up stale render workspace directory: {}", dir);
                            }
                        } catch (Exception e) {
                            log.warn("Failed cleaning stale render workspace {}: {}", dir, e.getMessage());
                        }
                    });
        } catch (IOException e) {
            log.warn("Failed scanning temp root {} for stale render directories: {}", tempRoot, e.getMessage());
        }
    }

    private void deleteDirectoryQuietly(Path dir) {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                }
            });
        } catch (IOException ignored) {
        }
    }

    @RabbitListener(
            queues = PipelineQueues.QUEUE_RENDER,
            containerFactory = "heavyStageRabbitListenerContainerFactory",
            ackMode = "MANUAL"
    )
    public void processRenderStage(
            StageExecutionEvent event,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag
    ) throws IOException {
        log.info("Processing RENDER stage for job: {}", event.getJobId());

        final String[] computedInputHash = {event.getInputHash()};
        try {
            transactionTemplate.executeWithoutResult(status -> {
                VideoJob job = jobRepository.findById(event.getJobId()).orElse(null);
                if (job == null || job.getStatus() == JobStatus.CANCELLED) {
                    return;
                }

                Script script = scriptRepository.findByJobId(job.getId()).stream().findFirst().orElse(null);
                if (script == null) {
                    log.error("No script found for job {}", job.getId());
                    return;
                }

                String inputHash = HashUtils.computeInputHash(job.getId(), StageType.RENDER, job.getDurationSec());
                computedInputHash[0] = inputHash;
                if (stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                        job.getId(), StageType.RENDER, inputHash, StageStatus.SUCCESS).isPresent()) {
                    log.info("Idempotent hit: Reusing previous successful RENDER run for job {}", job.getId());
                    return;
                }
                JobStageRun run = JobStageRun.builder()
                        .job(job)
                        .stage(StageType.RENDER)
                        .attempt(event.getAttempt())
                        .status(StageStatus.RUNNING)
                        .inputHash(inputHash)
                        .startedAt(Instant.now())
                        .build();
                stageRunRepository.save(run);

                Path workDir = null;
                try {
                    workDir = Files.createTempDirectory("kidstoon_render_" + job.getId() + "_");
                    processRenderWork(job, script, run, workDir);
                } catch (Exception ex) {
                    if (ex instanceof RuntimeException re) {
                        throw re;
                    }
                    throw new IllegalStateException(ex.getMessage(), ex);
                } finally {
                    if (workDir != null) {
                        try {
                            org.springframework.util.FileSystemUtils.deleteRecursively(workDir);
                        } catch (Exception ignored) {
                        }
                    }
                }
            });

            channel.basicAck(deliveryTag, false);
            log.info("Successfully completed RENDER stage for job {}", event.getJobId());

        } catch (Exception e) {
            log.error("Failed to execute RENDER stage for job {}", event.getJobId(), e);
            if (executionCoordinator.handleFailure(event, computedInputHash[0], e)) {
                channel.basicAck(deliveryTag, false);
            } else {
                channel.basicReject(deliveryTag, false);
            }
        }
    }

    private void processRenderWork(VideoJob job, Script script, JobStageRun run, Path workDir) throws Exception {
            JsonNode scriptRoot = objectMapper.readTree(script.getJsonPayload());

            // 1. Download Music Asset
            Optional<Asset> musicAssetOpt = assetRepository.findByJobIdAndType(job.getId(), AssetType.MUSIC).stream().findFirst();
            if (musicAssetOpt.isEmpty()) {
                throw new IllegalStateException("No music asset found for job " + job.getId());
            }
            Path localMusicPath = workDir.resolve("music.wav");
            storageService.downloadToFile(musicAssetOpt.get().getS3Key(), localMusicPath);

            // 2. Resolve / Download Scene Clips in deterministic sceneIndex order (fail closed on gaps)
            int expectedSceneCount = scriptRoot.path("scenes").isArray() ? scriptRoot.path("scenes").size() : 0;
            List<Asset> clipAssets = new ArrayList<>(assetRepository.findByJobIdAndType(job.getId(), AssetType.SCENE_CLIP));
            clipAssets.sort(Comparator.comparingInt(a -> a.getSceneIndex() != null ? a.getSceneIndex() : Integer.MAX_VALUE));
            if (clipAssets.isEmpty()) {
                throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED, "No scene clips found for job " + job.getId());
            }
            List<Path> localClipPaths = new ArrayList<>();

            for (Asset clipAsset : clipAssets) {
                int sceneIndex = clipAsset.getSceneIndex() != null ? clipAsset.getSceneIndex() : 1;
                Path localClip = workDir.resolve("scene_" + sceneIndex + ".mp4");
                String metadataJson = clipAsset.getMetadataJson() != null ? clipAsset.getMetadataJson() : "";

                if (metadataJson.contains("\"fallbackKenBurns\": true") || metadataJson.contains("\"fallbackKenBurns\":true")) {
                    // Generate Ken Burns clip from master scene image
                    Asset imgAsset = assetRepository.findFirstByJobIdAndTypeAndSceneIndex(
                                    job.getId(), AssetType.SCENE_IMAGE, sceneIndex)
                            .orElseThrow(() -> new KidsToonException(
                                    ErrorCode.RENDER_EXECUTION_FAILED,
                                    "Missing scene image for Ken Burns fallback on scene " + sceneIndex + " of job " + job.getId()));
                    Path localImg = workDir.resolve("scene_" + sceneIndex + "_img.png");
                    storageService.downloadToFile(imgAsset.getS3Key(), localImg);

                    int sceneDuration = (int) Math.max(1, (clipAsset.getDurationMs() != null ? clipAsset.getDurationMs() / 1000 : 10));
                    List<String> kbCmd = commandBuilder.buildKenBurnsClipCommand(localImg, sceneDuration, localClip);
                    processExecutor.execute(kbCmd, Duration.ofMinutes(3));
                } else {
                    storageService.downloadToFile(clipAsset.getS3Key(), localClip);
                }

                if (!Files.exists(localClip)) {
                    throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED,
                            "Rendered/downloaded clip missing on disk for scene " + sceneIndex + " of job " + job.getId());
                }
                localClipPaths.add(localClip);
            }

            if (expectedSceneCount > 0 && localClipPaths.size() < expectedSceneCount) {
                throw new KidsToonException(ErrorCode.RENDER_EXECUTION_FAILED,
                        "Incomplete scene clips for job " + job.getId() + ": expected " + expectedSceneCount + ", got " + localClipPaths.size());
            }

            // 3. Generate Subtitles (ASS karaoke and SRT for YouTube)
            Path localAss = workDir.resolve("subtitles.ass");
            subtitleGenerator.generateAssSubtitles(scriptRoot, VideoFormat.LANDSCAPE_16_9, localAss);

            Path localSrt = workDir.resolve("captions.srt");
            subtitleGenerator.generateSrtSubtitles(scriptRoot, localSrt);

            // Upload SRT caption asset
            String srtS3Key = TenantStorageKeyResolver.buildKey(
                    job.getTenant().getId(),
                    "jobs/" + job.getId() + "/captions",
                    script.getLanguage() + ".srt"
            );
            StoredObjectMetadata srtMeta = storageService.uploadFile(srtS3Key, localSrt, "text/plain");
            Asset srtAsset = Asset.builder()
                    .tenant(job.getTenant())
                    .job(job)
                    .type(AssetType.SUBTITLE)
                    .language(script.getLanguage())
                    .s3Key(srtMeta.getS3Key())
                    .mime("text/plain")
                    .sizeBytes(srtMeta.getSizeBytes())
                    .sha256(srtMeta.getSha256())
                    .build();
            assetRepository.save(srtAsset);

            // 4. Render Requested Video Formats
            List<String> requestedFormats = job.getRequestedFormats().isEmpty()
                    ? List.of("16:9")
                    : job.getRequestedFormats();

            Path master169Video = null;

            for (String formatLabel : requestedFormats) {
                VideoFormat format = switch (formatLabel) {
                    case "9:16", "SHORTS_9_16" -> VideoFormat.SHORTS_9_16;
                    case "1:1", "SQUARE_1_1" -> VideoFormat.SQUARE_1_1;
                    default -> VideoFormat.LANDSCAPE_16_9;
                };

                log.info("Rendering format {} for job {}", format.name(), job.getId());
                Path renderedVideo = workDir.resolve("final_" + format.name().toLowerCase() + ".mp4");

                // Generate ASS subtitles formatted specifically for this aspect ratio
                Path formatAss = workDir.resolve("subtitles_" + format.name() + ".ass");
                subtitleGenerator.generateAssSubtitles(scriptRoot, format, formatAss);

                List<String> assembleCmd = commandBuilder.buildAssembleCommand(
                        localClipPaths, localMusicPath, formatAss, format, renderedVideo
                );
                processExecutor.execute(assembleCmd, Duration.ofMinutes(15));

                // Verify with ffprobe (>=95% of expected job duration)
                ffprobeVerifier.verifyRenderedVideo(renderedVideo, job.getDurationSec());

                if (format == VideoFormat.LANDSCAPE_16_9) {
                    master169Video = renderedVideo;
                }

                // Upload to S3 under tenant-scoped prefix
                String renderS3Key = TenantStorageKeyResolver.buildKey(
                        job.getTenant().getId(),
                        "jobs/" + job.getId() + "/renders",
                        "video_" + format.name().toLowerCase() + "_" + script.getLanguage() + ".mp4"
                );
                StoredObjectMetadata renderMeta = storageService.uploadFile(renderS3Key, renderedVideo, "video/mp4");

                Asset renderAsset = Asset.builder()
                        .tenant(job.getTenant())
                        .job(job)
                        .type(AssetType.RENDER)
                        .format(format)
                        .language(script.getLanguage())
                        .s3Key(renderMeta.getS3Key())
                        .mime("video/mp4")
                        .sizeBytes(renderMeta.getSizeBytes())
                        .sha256(renderMeta.getSha256())
                        .width(format.getWidth())
                        .height(format.getHeight())
                        .durationMs(job.getDurationSec() * 1000L)
                        .build();
                assetRepository.save(renderAsset);
            }

            if (master169Video == null && !localClipPaths.isEmpty()) {
                master169Video = workDir.resolve("final_landscape_16_9.mp4");
            }

            // 5. Generate Thumbnail (1280x720 JPEG) & Preview (480p)
            if (master169Video != null && Files.exists(master169Video)) {
                // Extract sharp frame at ~2.0 seconds
                Path localThumb = workDir.resolve("thumbnail.jpg");
                List<String> thumbCmd = commandBuilder.buildThumbnailCommand(master169Video, 2.0, localThumb);
                processExecutor.execute(thumbCmd, Duration.ofSeconds(30));

                String thumbS3Key = TenantStorageKeyResolver.buildKey(
                        job.getTenant().getId(),
                        "jobs/" + job.getId() + "/thumbnails",
                        "thumbnail_1280x720.jpg"
                );
                StoredObjectMetadata thumbMeta = storageService.uploadFile(thumbS3Key, localThumb, "image/jpeg");

                Asset thumbAsset = Asset.builder()
                        .tenant(job.getTenant())
                        .job(job)
                        .type(AssetType.THUMBNAIL)
                        .format(VideoFormat.LANDSCAPE_16_9)
                        .language(script.getLanguage())
                        .s3Key(thumbMeta.getS3Key())
                        .mime("image/jpeg")
                        .sizeBytes(thumbMeta.getSizeBytes())
                        .sha256(thumbMeta.getSha256())
                        .width(1280)
                        .height(720)
                        .build();
                assetRepository.save(thumbAsset);

                // 480p Web Preview
                Path localPreview = workDir.resolve("preview_480p.mp4");
                List<String> prevCmd = commandBuilder.buildPreviewCommand(master169Video, localPreview);
                processExecutor.execute(prevCmd, Duration.ofMinutes(5));

                String prevS3Key = TenantStorageKeyResolver.buildKey(
                        job.getTenant().getId(),
                        "jobs/" + job.getId() + "/previews",
                        "preview_480p.mp4"
                );
                StoredObjectMetadata prevMeta = storageService.uploadFile(prevS3Key, localPreview, "video/mp4");

                Asset prevAsset = Asset.builder()
                        .tenant(job.getTenant())
                        .job(job)
                        .type(AssetType.PREVIEW)
                        .format(VideoFormat.LANDSCAPE_16_9)
                        .s3Key(prevMeta.getS3Key())
                        .mime("video/mp4")
                        .sizeBytes(prevMeta.getSizeBytes())
                        .sha256(prevMeta.getSha256())
                        .build();
                assetRepository.save(prevAsset);
            }

            // 6. Advance State Machine
            stateMachine.transition(job, JobStatus.RENDERED);
            JobStatus nextStatus = stateMachine.getPostRenderStatus(job.getPublishMode());
            stateMachine.transition(job, nextStatus);
            jobRepository.save(job);

            run.setStatus(StageStatus.SUCCESS);
            run.setFinishedAt(Instant.now());
            run.setCostUsd(BigDecimal.ZERO);
            run.setProvider("FFMPEG_6");
            stageRunRepository.save(run);

            // If publishMode is not REQUIRE_APPROVAL, dispatch per-target DistributionTriggerEvent immediately
            if (nextStatus == JobStatus.DISTRIBUTING) {
                List<DistributionTarget> targets = targetRepository.findByJobId(job.getId());
                if (targets.isEmpty()) {
                    log.warn("Job {} entered DISTRIBUTING with zero DistributionTarget rows", job.getId());
                } else {
                    for (DistributionTarget target : targets) {
                        if (target.getStatus() == DistributionStatus.PLANNED || target.getStatus() == DistributionStatus.QUEUED) {
                            outboxService.publishEvent(
                                    "DistributionTriggerEvent",
                                    target.getId().toString(),
                                    DistributionTriggerEvent.builder()
                                            .targetId(target.getId())
                                            .jobId(job.getId())
                                            .tenantId(job.getTenant() != null ? job.getTenant().getId() : null)
                                            .channelId(target.getChannel().getId())
                                            .format(target.getFormat())
                                            .language(target.getLanguage())
                                            .timestamp(Instant.now())
                                            .build()
                            );
                        }
                    }
                }
            }

            // Publish status changed event for Web UI
            outboxService.publish(
                    "VideoJob", job.getId().toString(), "JobStatusChangedEvent",
                    JobStatusChangedEvent.builder()
                            .jobId(job.getId())
                            .previousStatus(JobStatus.CLIPS_READY)
                            .newStatus(nextStatus)
                            .message(nextStatus == JobStatus.AWAITING_APPROVAL ? "Video tayyor. Inson tasdig'i kutilmoqda" : "Video tayyor. YouTube ga yuklanmoqda")
                            .messageCode(nextStatus == JobStatus.AWAITING_APPROVAL ? "job.render.awaitingApproval" : "job.render.uploading")
                            .progressPercent(nextStatus == JobStatus.AWAITING_APPROVAL ? 90 : 92)
                            .build()
            );
    }
}
