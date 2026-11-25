package uz.kidstoon.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.http.ResponseEntity;
import uz.kidstoon.api.dto.JobDtos;
import uz.kidstoon.api.dto.JobDtos.CreateJobRequest;
import uz.kidstoon.api.dto.JobDtos.RegenerateSceneRequest;
import uz.kidstoon.api.dto.JobDtos.RegenerateSceneResponse;
import uz.kidstoon.api.dto.JobDtos.UpdateScriptRequest;
import uz.kidstoon.api.dto.JobDtos.VideoJobResponse;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.billing.PricingEngine;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.ContentModerationLogRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.SeriesRepository;
import uz.kidstoon.domain.repository.StylePresetRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;
import uz.kidstoon.storage.service.StorageService;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class JobResilienceAndEditingTest {

    @Mock private VideoJobRepository videoJobRepository;
    @Mock private JobStageRunRepository stageRunRepository;
    @Mock private AssetRepository assetRepository;
    @Mock private DistributionTargetRepository targetRepository;
    @Mock private ScriptRepository scriptRepository;
    @Mock private StylePresetRepository stylePresetRepository;
    @Mock private SeriesRepository seriesRepository;
    @Mock private CartoonCharacterRepository characterRepository;
    @Mock private YouTubeChannelRepository channelRepository;
    @Mock private JobStateMachine jobStateMachine;
    @Mock private OutboxService outboxService;
    @Mock private StorageService storageService;
    @Mock private uz.kidstoon.youtube.distribution.DistributionPlanner distributionPlanner;
    @Mock private uz.kidstoon.api.sse.JobProgressSseEmitterRegistry sseRegistry;
    @Mock private uz.kidstoon.api.sse.SseTicketService sseTicketService;
    @Mock private CreditService creditService;
    @Mock private PricingEngine pricingEngine;
    @Mock private TenantRepository tenantRepository;
    @Mock private ContentSafetyGuard safetyGuard;
    @Mock private ContentModerationLogRepository moderationLogRepository;
    @Mock private ScriptSchemaValidator schemaValidator;
    @Mock private ImageProvider imageProvider;

    @InjectMocks
    private JobController jobController;

    private UUID tenantId;
    private UUID jobId;
    private Tenant tenant;
    private UserAccount userAccount;
    private UserPrincipal principal;
    private VideoJob job;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        jobId = UUID.randomUUID();

        tenant = Tenant.builder()
                .name("Animation Lab")
                .planId("studio")
                .concurrencyLimit(2)
                .moderationViolationCount(0)
                .build();
        tenant.setId(tenantId);

        userAccount = UserAccount.builder()
                .email("animator@kidstoon.uz")
                .displayName("Animator")
                .status(UserAccountStatus.ACTIVE)
                .build();
        userAccount.setId(UUID.randomUUID());
        principal = new UserPrincipal(userAccount, tenantId, TenantRole.OWNER);

        job = VideoJob.builder()
                .tenant(tenant)
                .topic("A happy kitten playing with leaves")
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .priority(7)
                .durationSec(60)
                .creditsReserved(20L)
                .creditsCharged(0L)
                .requiresScriptReview(false)
                .scriptApproved(true)
                .build();
        job.setId(jobId);
        job.setCreatedAt(Instant.now());
        TenantContextHolder.setContext(TenantContext.of(tenantId, userAccount.getId(), TenantRole.OWNER));
    }

    @org.junit.jupiter.api.AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Should block job creation and increment violations if topic violates safety guard")
    void testCreateJobSafetyViolation() {
        CreateJobRequest request = new CreateJobRequest();
        request.setTopic("Spiderman fighting with weapons and blood");

        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(safetyGuard.checkContent(request.getTopic())).thenReturn(
                ModerationResult.builder()
                        .safe(false)
                        .category("COPYRIGHT")
                        .flaggedTerms(List.of("COPYRIGHT:spiderman"))
                        .reason("Flagged: spiderman")
                        .explanation("Content contains copyrighted characters (Spider-Man).")
                        .build()
        );

        assertThatThrownBy(() -> jobController.createJob(request, principal))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("copyrighted characters");

        verify(moderationLogRepository).save(any());
        verify(tenantRepository).save(tenant);
        assertThat(tenant.getModerationViolationCount()).isEqualTo(1);
        assertThat(tenant.isFlaggedForReview()).isFalse();
    }

    @Test
    @DisplayName("Should flag tenant for review if moderation violation count reaches 3")
    void testTenantFlaggedAfterThreeViolations() {
        tenant.setModerationViolationCount(2);

        CreateJobRequest request = new CreateJobRequest();
        request.setTopic("Mickey Mouse");

        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(safetyGuard.checkContent(request.getTopic())).thenReturn(
                ModerationResult.builder()
                        .safe(false)
                        .category("COPYRIGHT")
                        .explanation("Copyright violation.")
                        .build()
        );

        assertThatThrownBy(() -> jobController.createJob(request, principal))
                .isInstanceOf(KidsToonException.class);

        assertThat(tenant.getModerationViolationCount()).isEqualTo(3);
        assertThat(tenant.isFlaggedForReview()).isTrue();
    }

    @Test
    @DisplayName("Should reject job creation when tenant concurrency limit is exceeded")
    void testConcurrencyLimitExceeded() {
        CreateJobRequest request = new CreateJobRequest();
        request.setTopic("A playful puppy");

        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(safetyGuard.checkContent(request.getTopic())).thenReturn(
                ModerationResult.builder().safe(true).build()
        );
        when(videoJobRepository.countByTenantIdAndStatusIn(eq(tenantId), any())).thenReturn(2L); // Limit is 2

        assertThatThrownBy(() -> jobController.createJob(request, principal))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Tenant concurrency limit exceeded");
    }

    @Test
    @DisplayName("Should set studio plan priority to 7 and save job")
    void testPlanPriorityAssigned() {
        CreateJobRequest request = new CreateJobRequest();
        request.setTopic("Friendly forest bear");

        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(safetyGuard.checkContent(request.getTopic())).thenReturn(ModerationResult.builder().safe(true).build());
        when(videoJobRepository.countByTenantIdAndStatusIn(eq(tenantId), any())).thenReturn(0L);
        when(pricingEngine.calculateCredits(anyInt(), any(), any(), any())).thenReturn(20L);
        when(videoJobRepository.save(any(VideoJob.class))).thenAnswer(i -> {
            VideoJob j = i.getArgument(0);
            j.setId(UUID.randomUUID());
            j.setCreatedAt(Instant.now());
            return j;
        });

        ResponseEntity<VideoJobResponse> response = jobController.createJob(request, principal);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getPriority()).isEqualTo(7); // Studio = 7
        verify(outboxService).publishEvent(eq("StageExecutionEvent"), anyString(), any());
    }

    @Test
    @DisplayName("Should update script and validate schema")
    void testUpdateScriptSuccess() {
        String validJson = "{\"scenes\":[]}";
        UpdateScriptRequest request = new UpdateScriptRequest(validJson);

        when(videoJobRepository.findByIdAndTenantId(jobId, tenantId)).thenReturn(Optional.of(job));
        when(schemaValidator.validate(validJson, 60)).thenReturn(List.of()); // No errors
        when(scriptRepository.findByJobIdAndJobTenantId(jobId, tenantId)).thenReturn(List.of());
        when(scriptRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ResponseEntity<JobDtos.JobDetailResponse> response = jobController.updateScript(jobId, request);

        assertThat(response.getBody()).isNotNull();
        verify(scriptRepository).save(any(Script.class));
    }

    @Test
    @DisplayName("Should approve script and advance to CHARACTERS stage")
    void testApproveScriptAdvancesStage() {
        job.setRequiresScriptReview(true);
        job.setScriptApproved(false);

        when(videoJobRepository.findByIdAndTenantId(jobId, tenantId)).thenReturn(Optional.of(job));
        when(videoJobRepository.save(any())).thenAnswer(i -> i.getArgument(0));

        ResponseEntity<VideoJobResponse> response = jobController.approveScript(jobId);

        assertThat(response.getBody()).isNotNull();
        assertThat(job.isScriptApproved()).isTrue();
        assertThat(job.getCurrentStage()).isEqualTo(StageType.CHARACTERS);
        verify(outboxService).publishEvent(eq("StageExecutionEvent"), eq(jobId.toString()), any());
    }

    @Test
    @DisplayName("Should regenerate single scene asset without full pipeline rerun")
    void testRegenerateScene() {
        Script script = Script.builder().job(job).jsonPayload("{}").build();

        when(videoJobRepository.findByIdAndTenantId(jobId, tenantId)).thenReturn(Optional.of(job));
        when(scriptRepository.findByJobIdAndJobTenantId(jobId, tenantId)).thenReturn(List.of(script));
        when(imageProvider.generateImage(any())).thenReturn(
                ImageGenerationResult.builder().imageBytes(new byte[]{1, 2, 3}).build()
        );
        when(assetRepository.findFirstByJobIdAndTenantIdAndTypeAndSceneIndex(jobId, tenantId, uz.kidstoon.common.enums.AssetType.SCENE_IMAGE, 1))
                .thenReturn(Optional.empty());

        RegenerateSceneRequest request = new RegenerateSceneRequest("Little teddy bear", true, false);
        ResponseEntity<RegenerateSceneResponse> response = jobController.regenerateScene(jobId, 1, request);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getSceneIndex()).isEqualTo(1);
        assertThat(response.getBody().getImageS3Key()).contains("scene_1_regen.png");
        verify(storageService).upload(contains("scene_1_regen.png"), any(), anyLong(), eq("image/png"));
        verify(assetRepository).save(any(Asset.class));
    }

    @Test
    @DisplayName("Should generate presigned download URL for rendered video")
    void testDownloadVideoPresignedUrl() {
        Asset renderAsset = Asset.builder()
                .job(job)
                .tenant(tenant)
                .type(uz.kidstoon.common.enums.AssetType.RENDER)
                .s3Key("tenants/123/renders/final.mp4")
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .mime("video/mp4")
                .build();
        renderAsset.setId(UUID.randomUUID());

        when(videoJobRepository.findByIdAndTenantId(jobId, tenantId)).thenReturn(Optional.of(job));
        when(assetRepository.findByJobIdAndTenantIdAndType(jobId, tenantId, uz.kidstoon.common.enums.AssetType.RENDER))
                .thenReturn(List.of(renderAsset));
        when(storageService.generatePresignedUrl(eq("tenants/123/renders/final.mp4"), any()))
                .thenReturn("https://s3.kidstoon.uz/presigned-final.mp4");

        var response = jobController.getDownloadUrl(jobId, "LANDSCAPE_16_9", "uz", principal);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getDownloadUrl()).isEqualTo("https://s3.kidstoon.uz/presigned-final.mp4");
        assertThat(response.getBody().getS3Key()).isEqualTo("tenants/123/renders/final.mp4");
    }
}
