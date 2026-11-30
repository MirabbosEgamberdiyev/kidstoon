package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import java.util.Map;
import uz.kidstoon.api.dto.JobDtos;
import uz.kidstoon.api.dto.JobDtos.CreateJobRequest;
import uz.kidstoon.api.dto.JobDtos.DistributionTargetResponse;
import uz.kidstoon.api.dto.JobDtos.JobApprovalRequest;
import uz.kidstoon.api.dto.JobDtos.JobDetailResponse;
import uz.kidstoon.api.dto.JobDtos.StageRunResponse;
import uz.kidstoon.api.dto.JobDtos.AssetResponse;
import uz.kidstoon.api.dto.JobDtos.VideoJobResponse;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.api.sse.JobProgressSseEmitterRegistry;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.CartoonCharacter;
import uz.kidstoon.domain.entity.ContentModerationLog;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.Series;
import uz.kidstoon.domain.entity.StylePreset;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.ContentModerationLogRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.SeriesRepository;
import uz.kidstoon.domain.repository.StylePresetRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.youtube.distribution.DistributionPlanner;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Tag(name = "Video Jobs", description = "Lifecycle management of musical cartoon generation jobs")
@RestController
@RequestMapping("/api/v1/jobs")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class JobController {

    private final VideoJobRepository videoJobRepository;
    private final JobStageRunRepository stageRunRepository;
    private final AssetRepository assetRepository;
    private final DistributionTargetRepository targetRepository;
    private final ScriptRepository scriptRepository;
    private final StylePresetRepository stylePresetRepository;
    private final SeriesRepository seriesRepository;
    private final CartoonCharacterRepository characterRepository;
    private final YouTubeChannelRepository channelRepository;
    private final JobStateMachine jobStateMachine;
    private final OutboxService outboxService;
    private final StorageService storageService;
    private final DistributionPlanner distributionPlanner;
    private final JobProgressSseEmitterRegistry sseRegistry;
    private final uz.kidstoon.api.sse.SseTicketService sseTicketService;
    private final uz.kidstoon.domain.billing.CreditService creditService;
    private final uz.kidstoon.domain.billing.PricingEngine pricingEngine;
    private final uz.kidstoon.domain.repository.TenantRepository tenantRepository;
    private final ContentSafetyGuard safetyGuard;
    private final ContentModerationLogRepository moderationLogRepository;
    private final ScriptSchemaValidator schemaValidator;
    private final ImageProvider imageProvider;

    @Operation(summary = "Create and trigger new video generation job")
    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<VideoJobResponse> createJob(
            @Valid @RequestBody CreateJobRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        log.info("Creating new cartoon job: topic='{}', language='{}'", request.getTopic(), request.getLanguage());

        UUID tenantId = requireTenantId(principal);

        StylePreset stylePreset = null;
        if (request.getStylePresetId() != null) {
            stylePreset = stylePresetRepository.findAvailableById(request.getStylePresetId(), tenantId)
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Style preset not found: " + request.getStylePresetId()));
        }

        Series series = null;
        if (request.getSeriesId() != null) {
            series = seriesRepository.findByIdAndTenantId(request.getSeriesId(), tenantId)
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Series not found: " + request.getSeriesId()));
        }

        List<CartoonCharacter> characters = new ArrayList<>();
        if (request.getCharacterIds() != null && !request.getCharacterIds().isEmpty()) {
            characters = characterRepository.findAllByIdInAndTenantId(request.getCharacterIds(), tenantId);
            long distinctCount = request.getCharacterIds().stream().distinct().count();
            if (characters.size() != distinctCount) {
                throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "One or more characters not found");
            }
        }

        List<String> formatStrings = request.getFormats().stream()
                .map(Enum::name)
                .toList();

        uz.kidstoon.domain.entity.Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        // 1. Content Safety Pre-check on User Topic
        ModerationResult modResult = safetyGuard.checkContent(request.getTopic());
        if (!modResult.isSafe()) {
            ContentModerationLog modLog = ContentModerationLog.builder()
                    .tenant(tenant)
                    .user(principal != null ? principal.getUser() : null)
                    .source("USER_TOPIC")
                    .flaggedTerms(modResult.getFlaggedTerms())
                    .reason(modResult.getReason())
                    .contentSnippet(request.getTopic())
                    .severity("HIGH")
                    .build();
            moderationLogRepository.save(modLog);

            int violations = tenant.getModerationViolationCount() + 1;
            tenant.setModerationViolationCount(violations);
            if (violations >= 3) {
                tenant.setFlaggedForReview(true);
                log.warn("Tenant {} automatically flagged for review after {} moderation violations", tenant.getId(), violations);
            }
            tenantRepository.save(tenant);

            throw new KidsToonException(ErrorCode.PROMPT_SAFETY_VIOLATION, modResult.getExplanation());
        }

        // 2. Concurrency Throttling Check
        long activeJobs = videoJobRepository.countByTenantIdAndStatusIn(
                tenant.getId(),
                List.of(JobStatus.PENDING, JobStatus.SCRIPT_READY, JobStatus.CHARACTERS_READY, JobStatus.MUSIC_READY, JobStatus.IMAGES_READY, JobStatus.CLIPS_READY, JobStatus.RENDERED, JobStatus.DISTRIBUTING)
        );
        if (activeJobs >= tenant.getConcurrencyLimit()) {
            throw new KidsToonException(
                    ErrorCode.CONFLICT,
                    "Tenant concurrency limit exceeded (" + tenant.getConcurrencyLimit() + " concurrent jobs). Please wait for ongoing jobs to complete."
            );
        }

        // 3. Plan-based Priority
        int priority = switch (tenant.getPlanId() != null ? tenant.getPlanId().toLowerCase() : "free") {
            case "enterprise" -> 10;
            case "studio" -> 7;
            case "creator" -> 5;
            default -> 1;
        };

        long requiredCredits = pricingEngine.calculateCredits(
                60,
                formatStrings,
                List.of(request.getLanguage() != null ? request.getLanguage() : "uz"),
                null
        );

        VideoJob job = VideoJob.builder()
                .tenant(tenant)
                .topic(request.getTopic())
                .languages(List.of(request.getLanguage() != null ? request.getLanguage() : "uz"))
                .durationSec(60)
                .style(stylePreset)
                .series(series)
                .publishMode(request.getPublishMode())
                .requestedFormats(formatStrings)
                .budgetLimitUsd(request.getBudgetLimitUsd())
                .createdBy(principal != null ? principal.getUser() : null)
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .creditsReserved(requiredCredits)
                .creditsCharged(0L)
                .priority(priority)
                .requiresScriptReview(request.isRequiresScriptReview())
                .scriptApproved(!request.isRequiresScriptReview())
                .build();

        VideoJob savedJob = videoJobRepository.save(job);

        // Pre-reserve credits atomically (validates balance and records ledger)
        creditService.reserveCredits(tenant.getId(), savedJob.getId(), requiredCredits);

        // Pre-plan distribution targets if target channels specified
        if (request.getTargetChannelIds() != null && !request.getTargetChannelIds().isEmpty()) {
            List<YouTubeChannel> channels = channelRepository.findAllByIdInAndTenantId(request.getTargetChannelIds(), tenantId);
            long distinctChannels = request.getTargetChannelIds().stream().distinct().count();
            if (channels.size() != distinctChannels) {
                throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "One or more YouTube channels not found");
            }
            distributionPlanner.planDistribution(savedJob, channels);
        }

        // Trigger the first stage (Script Generation) via Transactional Outbox with Plan Priority
        outboxService.publishEvent(
                "StageExecutionEvent",
                savedJob.getId().toString(),
                StageExecutionEvent.builder()
                        .jobId(savedJob.getId())
                        .tenantId(tenant.getId())
                        .stage(StageType.SCRIPT)
                        .attempt(1)
                        .priority(priority)
                        .inputHash(UUID.randomUUID().toString().substring(0, 8))
                        .timestamp(Instant.now())
                        .build()
        );

        log.info("Job {} successfully created and SCRIPT stage triggered", savedJob.getId());
        return ResponseEntity.ok(toJobResponse(savedJob));
    }

    @Operation(summary = "Get paginated list of jobs with optional status filter")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<Page<VideoJobResponse>> listJobs(
            @RequestParam(required = false) JobStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<VideoJob> jobPage = (status != null)
                ? videoJobRepository.findByTenantIdAndStatus(tenantId, status, pageable)
                : videoJobRepository.findByTenantId(tenantId, pageable);

        return ResponseEntity.ok(jobPage.map(this::toJobResponse));
    }

    @Operation(summary = "Get detailed information about a job including stages, assets, and distribution targets")
    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<JobDetailResponse> getJobDetails(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        String scriptJson = scriptRepository.findByJobIdAndJobTenantId(id, tenantId).stream()
                .findFirst()
                .map(Script::getJsonPayload)
                .orElse(null);

        List<StageRunResponse> stages = stageRunRepository.findByJobIdAndJobTenantIdOrderByStartedAtDesc(id, tenantId).stream()
                .map(this::toStageResponse)
                .toList();

        List<AssetResponse> assets = assetRepository.findByJobIdAndTenantId(id, tenantId).stream()
                .map(this::toAssetResponse)
                .toList();

        List<DistributionTargetResponse> targets = targetRepository.findByJobIdAndTenantId(id, tenantId).stream()
                .map(this::toTargetResponse)
                .toList();

        return ResponseEntity.ok(JobDetailResponse.builder()
                .job(toJobResponse(job))
                .scriptJson(scriptJson)
                .stages(stages)
                .assets(assets)
                .distributionTargets(targets)
                .build());
    }

    @Operation(summary = "Approve a job awaiting review to start distribution")
    @PostMapping("/{id}/approve")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<VideoJobResponse> approveJob(
            @PathVariable UUID id,
            @RequestBody(required = false) JobApprovalRequest request,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = requireTenantId(principal);
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        boolean approved = request == null || request.isApproved();

        if (approved) {
            job.setApprovedBy(principal != null ? principal.getUser() : null);
            job.setApprovedAt(Instant.now());
            jobStateMachine.transition(job, JobStatus.DISTRIBUTING);
            videoJobRepository.save(job);

            // Trigger planned distribution targets
            List<DistributionTarget> targets = targetRepository.findByJobIdAndTenantId(id, tenantId);
            for (DistributionTarget target : targets) {
                outboxService.publishEvent(
                        "DistributionTriggerEvent",
                        target.getId().toString(),
                        uz.kidstoon.common.events.DistributionTriggerEvent.builder()
                                .targetId(target.getId())
                                .jobId(job.getId())
                                .tenantId(tenantId)
                                .channelId(target.getChannel().getId())
                                .format(target.getFormat())
                                .language(target.getLanguage())
                                .timestamp(Instant.now())
                                .build()
                );
            }
            log.info("Job {} approved and transitioned to DISTRIBUTING", id);
        } else {
            jobStateMachine.transition(job, JobStatus.CANCELLED);
            job.setErrorMessage(request != null && request.getRejectionReason() != null ? request.getRejectionReason() : "Rejected by operator");
            if (job.getCreditsReserved() != null && job.getCreditsReserved() > 0 && job.getTenant() != null) {
                creditService.refundCredits(job.getTenant().getId(), job.getId(), job.getCreditsReserved(), "Job rejected during review");
                job.setCreditsReserved(0L);
            }
            videoJobRepository.save(job);
            log.info("Job {} rejected by operator and credits refunded", id);
        }

        return ResponseEntity.ok(toJobResponse(job));
    }

    @Operation(summary = "Cancel an in-progress or pending job")
    @PostMapping("/{id}/cancel")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<VideoJobResponse> cancelJob(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        jobStateMachine.transition(job, JobStatus.CANCELLED);
        if (job.getCreditsReserved() != null && job.getCreditsReserved() > 0 && job.getTenant() != null) {
            creditService.refundCredits(job.getTenant().getId(), job.getId(), job.getCreditsReserved(), "Job cancelled by user");
            job.setCreditsReserved(0L);
        }
        videoJobRepository.save(job);

        log.info("Job {} cancelled by user and credits refunded", id);
        return ResponseEntity.ok(toJobResponse(job));
    }

    @Operation(summary = "Retry a failed job from the failed stage")
    @PostMapping("/{id}/retry")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<VideoJobResponse> retryJob(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        if (job.getStatus() != JobStatus.FAILED) {
            throw new KidsToonException(ErrorCode.ILLEGAL_STATE_TRANSITION, "Only FAILED jobs can be retried");
        }

        StageType retryStage = job.getCurrentStage() != null ? job.getCurrentStage() : StageType.SCRIPT;
        if (retryStage == StageType.SCRIPT) {
            job.setCharactersCompleted(false);
            job.setMusicCompleted(false);
        } else if (retryStage == StageType.CHARACTERS) {
            job.setCharactersCompleted(false);
        } else if (retryStage == StageType.MUSIC) {
            job.setMusicCompleted(false);
        }
        JobStatus targetStatus = switch (retryStage) {
            case SCRIPT -> JobStatus.PENDING;
            case CHARACTERS -> JobStatus.SCRIPT_READY;
            case MUSIC -> job.isCharactersCompleted() ? JobStatus.CHARACTERS_READY : JobStatus.SCRIPT_READY;
            case IMAGES -> JobStatus.MUSIC_READY;
            case CLIPS -> JobStatus.IMAGES_READY;
            case RENDER -> JobStatus.CLIPS_READY;
            case DISTRIBUTION -> JobStatus.RENDERED;
        };

        jobStateMachine.transition(job, targetStatus);
        job.setErrorCode(null);
        job.setErrorMessage(null);
        videoJobRepository.save(job);

        outboxService.publishEvent(
                "StageExecutionEvent",
                job.getId().toString(),
                StageExecutionEvent.builder()
                        .jobId(job.getId())
                        .tenantId(tenantId)
                        .stage(retryStage)
                        .attempt(1)
                        .priority(job.getPriority())
                        .inputHash(UUID.randomUUID().toString().substring(0, 8))
                        .timestamp(Instant.now())
                        .build()
        );

        log.info("Retrying job {} from stage {}", id, retryStage);
        return ResponseEntity.ok(toJobResponse(job));
    }

    @Operation(summary = "Edit script scenes and narration before rendering")
    @PutMapping("/{id}/script")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<JobDetailResponse> updateScript(
            @PathVariable UUID id,
            @Valid @RequestBody JobDtos.UpdateScriptRequest request
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        // Content safety check on updated script
        safetyGuard.validateOrThrow(request.getScriptJson());

        // Validate JSON schema
        int targetDuration = job.getDurationSec() != null ? job.getDurationSec() : 60;
        List<String> schemaErrors = schemaValidator.validate(request.getScriptJson(), targetDuration);
        if (!schemaErrors.isEmpty()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Script validation failed: " + String.join("; ", schemaErrors));
        }

        Script script = scriptRepository.findByJobIdAndJobTenantId(job.getId(), tenantId).stream().findFirst()
                .orElseGet(() -> Script.builder()
                        .job(job)
                        .language(job.getLanguages() != null && !job.getLanguages().isEmpty() ? job.getLanguages().get(0) : "uz")
                        .schemaVersion("1.0")
                        .build());

        script.setJsonPayload(request.getScriptJson());
        script.setValidated(true);
        scriptRepository.save(script);

        log.info("Script for job {} successfully updated by user", id);
        return getJobDetails(id);
    }

    @Operation(summary = "Approve script to advance to asset generation stages")
    @PostMapping("/{id}/script/approve")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<VideoJobResponse> approveScript(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        job.setScriptApproved(true);
        job.setStatus(JobStatus.SCRIPT_READY);
        job.setCurrentStage(StageType.CHARACTERS);
        videoJobRepository.save(job);

        // Emit next stage (CHARACTERS)
        outboxService.publishEvent(
                "StageExecutionEvent",
                job.getId().toString(),
                StageExecutionEvent.builder()
                        .jobId(job.getId())
                        .tenantId(tenantId)
                        .stage(StageType.CHARACTERS)
                        .attempt(1)
                        .priority(job.getPriority())
                        .inputHash(UUID.randomUUID().toString().substring(0, 8))
                        .timestamp(Instant.now())
                        .build()
        );

        log.info("Script for job {} approved. Advanced to CHARACTERS stage.", id);
        return ResponseEntity.ok(toJobResponse(job));
    }

    @Operation(summary = "Granularly regenerate a single scene without restarting full pipeline")
    @PostMapping("/{id}/scenes/{sceneIndex}/regenerate")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<JobDtos.RegenerateSceneResponse> regenerateScene(
            @PathVariable UUID id,
            @PathVariable int sceneIndex,
            @RequestBody JobDtos.RegenerateSceneRequest request
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        Script script = scriptRepository.findByJobIdAndJobTenantId(job.getId(), tenantId).stream().findFirst()
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Script not found for job: " + id));

        String prompt = request.getPromptEn();
        if (prompt != null && !prompt.isBlank()) {
            safetyGuard.validateOrThrow(prompt);
        }

        String imageKey = null;

        if (request.isRegenerateImage()) {
            String finalPrompt = (prompt != null && !prompt.isBlank()) ? prompt : "Scene " + sceneIndex + " cartoon visual";
            long seed = 2000L + sceneIndex * 100L + System.currentTimeMillis() % 1000;

            ImagePromptRequest imgRequest = ImagePromptRequest.builder()
                    .promptEn(finalPrompt)
                    .format(VideoFormat.LANDSCAPE_16_9)
                    .width(1920)
                    .height(1080)
                    .seed(seed)
                    .build();

            ImageGenerationResult imgResult = imageProvider.generateImage(imgRequest);
            byte[] imageBytes = imgResult.getImageBytes();
            imageKey = "tenants/" + job.getTenant().getId() + "/jobs/" + job.getId() + "/images/scene_" + sceneIndex + "_regen.png";
            storageService.upload(imageKey, new java.io.ByteArrayInputStream(imageBytes), imageBytes.length, "image/png");

            // Update or save Asset
            Asset asset = assetRepository.findFirstByJobIdAndTenantIdAndTypeAndSceneIndex(job.getId(), tenantId, AssetType.SCENE_IMAGE, sceneIndex)
                    .orElseGet(() -> Asset.builder()
                            .tenant(job.getTenant())
                            .job(job)
                            .type(AssetType.SCENE_IMAGE)
                            .sceneIndex(sceneIndex)
                            .format(VideoFormat.LANDSCAPE_16_9)
                            .mime("image/png")
                            .build()
                    );
            asset.setS3Key(imageKey);
            asset.setSizeBytes((long) imageBytes.length);
            asset.setSha256(HashUtils.sha256(imageBytes));
            asset.setInputHash(HashUtils.computeInputHash(job.getId(), sceneIndex, finalPrompt, seed));
            assetRepository.save(asset);
        }

        String presignedImage = imageKey != null ? storageService.generatePresignedUrl(imageKey, Duration.ofMinutes(15)) : null;

        return ResponseEntity.ok(JobDtos.RegenerateSceneResponse.builder()
                .jobId(job.getId())
                .sceneIndex(sceneIndex)
                .imageS3Key(imageKey)
                .presignedImageUrl(presignedImage)
                .message("Scene " + sceneIndex + " successfully regenerated")
                .build());
    }

    @Operation(summary = "Generate a short-lived signed ticket for establishing an SSE connection")
    @PostMapping("/{id}/events/ticket")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<Map<String, Object>> issueSseTicket(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = requireTenantId(principal);
        videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));
        UUID userId = (principal != null && principal.getId() != null) ? principal.getId() : UUID.randomUUID();
        var ticket = sseTicketService.issueTicket(id, tenantId, userId);
        return ResponseEntity.ok(Map.of(
                "ticket", ticket.getTicket(),
                "jobId", ticket.getJobId(),
                "expiresAt", ticket.getExpiresAt().toString()
        ));
    }

    @Operation(summary = "Subscribe to live real-time progress events for a job via Server-Sent Events (SSE)")
    @GetMapping(value = {"/{id}/progress", "/{id}/events"}, produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public SseEmitter streamJobProgress(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal,
            @org.springframework.web.bind.annotation.RequestHeader(value = "Accept-Language", required = false) String acceptLanguage,
            @org.springframework.web.bind.annotation.RequestParam(value = "lang", required = false) String lang
    ) {
        UUID tenantId = requireTenantId(principal);
        videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));
        return sseRegistry.register(id, lang != null ? lang : acceptLanguage);
    }

    private VideoJobResponse toJobResponse(VideoJob job) {
        String lang = (job.getLanguages() != null && !job.getLanguages().isEmpty())
                ? job.getLanguages().get(0)
                : "uz";

        return VideoJobResponse.builder()
                .id(job.getId())
                .topic(job.getTopic())
                .language(lang)
                .status(job.getStatus())
                .currentStage(job.getCurrentStage())
                .publishMode(job.getPublishMode())
                .requestedFormats(job.getRequestedFormats())
                .costUsd(job.getCostUsd())
                .budgetLimitUsd(job.getBudgetLimitUsd())
                .creditsReserved(job.getCreditsReserved())
                .creditsCharged(job.getCreditsCharged())
                .moderationReason(job.getModerationReason())
                .scriptApproved(job.isScriptApproved())
                .priority(job.getPriority())
                .requiresScriptReview(job.isRequiresScriptReview())
                .errorCode(job.getErrorCode())
                .errorMessage(job.getErrorMessage())
                .createdAt(job.getCreatedAt())
                .updatedAt(job.getUpdatedAt())
                .build();
    }

    private StageRunResponse toStageResponse(JobStageRun run) {
        Long duration = (run.getStartedAt() != null && run.getFinishedAt() != null)
                ? Duration.between(run.getStartedAt(), run.getFinishedAt()).toMillis()
                : null;

        return StageRunResponse.builder()
                .id(run.getId())
                .stage(run.getStage())
                .status(run.getStatus())
                .attempt(run.getAttempt())
                .durationMs(duration)
                .errorMessage(run.getErrorMessage())
                .startedAt(run.getStartedAt())
                .finishedAt(run.getFinishedAt())
                .build();
    }

    @GetMapping("/{id}/download")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<JobDtos.DownloadVideoResponse> getDownloadUrl(
            @PathVariable UUID id,
            @RequestParam(required = false) String format,
            @RequestParam(required = false) String language,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = requireTenantId(principal);
        VideoJob job = videoJobRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Job not found: " + id));

        // Find rendered video assets
        List<Asset> renders = assetRepository.findByJobIdAndTenantIdAndType(job.getId(), tenantId, AssetType.RENDER);
        if (renders.isEmpty()) {
            throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Final render video not found for job: " + id);
        }

        Asset selectedAsset = renders.stream()
                .filter(a -> (format == null || a.getFormat() == null || a.getFormat().name().equalsIgnoreCase(format))
                        && (language == null || a.getLanguage() == null || a.getLanguage().equalsIgnoreCase(language)))
                .findFirst()
                .orElse(renders.get(0));

        String presignedUrl = storageService.generatePresignedUrl(selectedAsset.getS3Key(), Duration.ofMinutes(15));

        return ResponseEntity.ok(JobDtos.DownloadVideoResponse.builder()
                .jobId(job.getId())
                .assetId(selectedAsset.getId())
                .s3Key(selectedAsset.getS3Key())
                .downloadUrl(presignedUrl)
                .expiresInSeconds(900L)
                .build());
    }

    private AssetResponse toAssetResponse(Asset asset) {
        String presigned = null;
        try {
            presigned = storageService.generatePresignedUrl(asset.getS3Key(), Duration.ofMinutes(15));
        } catch (Exception e) {
            log.debug("Could not sign URL for asset {}", asset.getId());
        }

        return AssetResponse.builder()
                .id(asset.getId())
                .type(asset.getType())
                .sceneIndex(asset.getSceneIndex())
                .format(asset.getFormat())
                .language(asset.getLanguage())
                .mime(asset.getMime())
                .sizeBytes(asset.getSizeBytes())
                .s3Key(asset.getS3Key())
                .presignedUrl(presigned)
                .createdAt(asset.getCreatedAt())
                .build();
    }

    private DistributionTargetResponse toTargetResponse(DistributionTarget target) {
        return DistributionTargetResponse.builder()
                .id(target.getId())
                .channelId(target.getChannel().getId())
                .channelTitle(target.getChannel().getTitle())
                .format(target.getFormat())
                .language(target.getLanguage())
                .title(target.getTitle())
                .description(target.getDescription())
                .privacyStatus(target.getPrivacyStatus())
                .publishAt(target.getPublishAt())
                .status(target.getStatus())
                .youtubeVideoId(target.getYoutubeVideoId())
                .bytesUploaded(target.getBytesUploaded())
                .lastError(target.getLastError())
                .build();
    }

    private UUID requireTenantId(UserPrincipal principal) {
        if (principal != null && principal.getTenantId() != null) {
            return principal.getTenantId();
        }
        return TenantContextHolder.requireTenantId();
    }
}
