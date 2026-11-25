package uz.kidstoon.pipeline.workers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.StageRetryDispatcher;
import uz.kidstoon.domain.billing.JobFailureService;
import uz.kidstoon.domain.billing.StageExecutionCoordinator;
import uz.kidstoon.domain.entity.JobStageRun;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.music.MusicProvider;
import uz.kidstoon.storage.service.StorageService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PipelineWorkerReliabilityTest {

    @Mock private VideoJobRepository jobRepository;
    @Mock private JobStageRunRepository stageRunRepository;
    @Mock private ScriptRepository scriptRepository;
    @Mock private LlmProvider llmProvider;
    @Mock private OutboxService outboxService;
    @Mock private JobFailureService jobFailureService;
    @Mock private StageRetryDispatcher retryDispatcher;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private Channel channel;

    private TransactionTemplate transactionTemplate;
    private StageExecutionCoordinator executionCoordinator;

    @BeforeEach
    void setUp() {
        transactionTemplate = new TransactionTemplate(transactionManager);
        executionCoordinator = new StageExecutionCoordinator(jobFailureService, retryDispatcher);
    }

    @Test
    @DisplayName("P0-9: ScriptStageWorker schedules delayed retry and acks original instead of basicNack(requeue=true)")
    void shouldNotCallBasicNackRequeueTrueOnTransientFailure() throws Exception {
        ScriptStageWorker worker = new ScriptStageWorker(
                jobRepository, stageRunRepository, scriptRepository, llmProvider,
                new JobStateMachine(), outboxService, transactionTemplate, executionCoordinator
        );
        UUID jobId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("T1").build();
        tenant.setId(UUID.randomUUID());
        VideoJob job = VideoJob.builder()
                .tenant(tenant)
                .topic("Friendly fox")
                .languages(List.of("uz"))
                .durationSec(60)
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .build();
        job.setId(jobId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(llmProvider.generateScript(any())).thenThrow(new RuntimeException("Transient 503"));
        when(retryDispatcher.isRetryable(any())).thenReturn(true);
        when(retryDispatcher.getMaxAttempts()).thenReturn(3);

        StageExecutionEvent event = StageExecutionEvent.builder()
                .jobId(jobId)
                .tenantId(tenant.getId())
                .stage(StageType.SCRIPT)
                .attempt(1)
                .build();

        worker.processScriptStage(event, channel, 42L);

        verify(channel, never()).basicNack(anyLong(), anyBoolean(), eq(true));
        verify(retryDispatcher).scheduleStageRetry(eq(event), any());
        verify(channel).basicAck(42L, false);
        verify(jobFailureService, never()).failAndRefund(any(), any(), any(), any());
    }

    @Test
    @DisplayName("P0-9 & P1-14: ScriptStageWorker refunds credits and rejects to DLQ when attempts exhausted")
    void shouldFailAndRefundWhenRetryAttemptsExhausted() throws Exception {
        ScriptStageWorker worker = new ScriptStageWorker(
                jobRepository, stageRunRepository, scriptRepository, llmProvider,
                new JobStateMachine(), outboxService, transactionTemplate, executionCoordinator
        );
        UUID jobId = UUID.randomUUID();
        VideoJob job = VideoJob.builder()
                .topic("Friendly fox")
                .languages(List.of("uz"))
                .durationSec(60)
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .build();
        job.setId(jobId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(llmProvider.generateScript(any())).thenThrow(new KidsToonException(ErrorCode.ACCESS_DENIED));
        when(retryDispatcher.isRetryable(any())).thenReturn(false);

        worker.processScriptStage(
                StageExecutionEvent.builder().jobId(jobId).stage(StageType.SCRIPT).attempt(1).build(),
                channel, 43L
        );

        verify(retryDispatcher, never()).scheduleStageRetry(any(), any());
        verify(jobFailureService).failAndRefund(eq(jobId), eq(StageType.SCRIPT), eq(ErrorCode.ACCESS_DENIED.getCode()), anyString());
        verify(channel).basicReject(43L, false);
    }

    @Test
    @DisplayName("P0-7: ScriptStageWorker must publish StageExecutionEvent (not STAGE_READY) to outbox")
    void shouldPublishStageExecutionEventTypeOnSuccess() throws Exception {
        ScriptStageWorker worker = new ScriptStageWorker(
                jobRepository, stageRunRepository, scriptRepository, llmProvider,
                new JobStateMachine(), outboxService, transactionTemplate, executionCoordinator
        );
        UUID jobId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("T1").build();
        tenant.setId(UUID.randomUUID());
        VideoJob job = VideoJob.builder()
                .tenant(tenant)
                .topic("Friendly fox")
                .languages(List.of("uz"))
                .durationSec(60)
                .status(JobStatus.PENDING)
                .currentStage(StageType.SCRIPT)
                .build();
        job.setId(jobId);

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(llmProvider.generateScript(any())).thenReturn(ScriptGenerationResult.builder()
                .jsonPayload("{}")
                .schemaVersion("1.0")
                .validated(true)
                .costUsd(BigDecimal.ONE)
                .build());
        when(scriptRepository.save(any(Script.class))).thenAnswer(inv -> {
            Script s = inv.getArgument(0);
            if (s.getId() == null) {
                s.setId(UUID.randomUUID());
            }
            return s;
        });

        worker.processScriptStage(
                StageExecutionEvent.builder().jobId(jobId).tenantId(tenant.getId()).stage(StageType.SCRIPT).attempt(1).build(),
                channel,
                7L
        );

        ArgumentCaptor<String> eventTypes = ArgumentCaptor.forClass(String.class);
        verify(outboxService, atLeast(2)).publish(eq("VideoJob"), eq(jobId.toString()), eventTypes.capture(), any());
        assertThat(eventTypes.getAllValues()).doesNotContain("STAGE_READY");
        assertThat(eventTypes.getAllValues()).contains("StageExecutionEvent");
        verify(channel).basicAck(7L, false);
    }

    @Test
    @DisplayName("P1-13: CharacterStageWorker skips provider invocation when successful run already exists (idempotency)")
    void shouldSkipCharacterGenerationOnIdempotentRedelivery() throws Exception {
        AssetRepository assetRepo = mock(AssetRepository.class);
        CartoonCharacterRepository charRepo = mock(CartoonCharacterRepository.class);
        ImageProvider imgProvider = mock(ImageProvider.class);
        StorageService storageService = mock(StorageService.class);

        CharacterStageWorker worker = new CharacterStageWorker(
                jobRepository, scriptRepository, assetRepo, charRepo, stageRunRepository,
                imgProvider, storageService, new JobStateMachine(), outboxService, new ObjectMapper(),
                transactionTemplate, executionCoordinator
        );

        UUID jobId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("T1").build();
        tenant.setId(UUID.randomUUID());
        VideoJob job = VideoJob.builder().tenant(tenant).topic("T").languages(List.of("uz")).durationSec(30).status(JobStatus.SCRIPT_READY).build();
        job.setId(jobId);
        Script script = Script.builder().job(job).language("uz").jsonPayload("{\"characters\":[]}").validated(true).build();
        script.setId(UUID.randomUUID());

        when(jobRepository.findByIdWithLock(jobId)).thenReturn(Optional.of(job));
        when(scriptRepository.findByJobId(jobId)).thenReturn(List.of(script));
        when(stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                eq(jobId), eq(StageType.CHARACTERS), any(), eq(StageStatus.SUCCESS)))
                .thenReturn(Optional.of(JobStageRun.builder().job(job).stage(StageType.CHARACTERS).status(StageStatus.SUCCESS).build()));

        worker.processCharactersStage(
                StageExecutionEvent.builder().jobId(jobId).stage(StageType.CHARACTERS).attempt(1).build(),
                channel, 9L
        );

        verifyNoInteractions(imgProvider);
        verify(channel).basicAck(9L, false);
    }

    @Test
    @DisplayName("P1-13: MusicStageWorker skips provider invocation when successful run already exists (idempotency)")
    void shouldSkipMusicGenerationOnIdempotentRedelivery() throws Exception {
        AssetRepository assetRepo = mock(AssetRepository.class);
        MusicProvider musicProvider = mock(MusicProvider.class);
        StorageService storageService = mock(StorageService.class);

        MusicStageWorker worker = new MusicStageWorker(
                jobRepository, scriptRepository, assetRepo, stageRunRepository,
                musicProvider, storageService, new JobStateMachine(), outboxService, new ObjectMapper(),
                transactionTemplate, executionCoordinator
        );

        UUID jobId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("T1").build();
        tenant.setId(UUID.randomUUID());
        VideoJob job = VideoJob.builder().tenant(tenant).topic("T").languages(List.of("uz")).durationSec(30).status(JobStatus.SCRIPT_READY).build();
        job.setId(jobId);
        Script script = Script.builder().job(job).language("uz").jsonPayload("{}").validated(true).build();
        script.setId(UUID.randomUUID());

        when(jobRepository.findByIdWithLock(jobId)).thenReturn(Optional.of(job));
        when(scriptRepository.findByJobId(jobId)).thenReturn(List.of(script));
        when(stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(
                eq(jobId), eq(StageType.MUSIC), any(), eq(StageStatus.SUCCESS)))
                .thenReturn(Optional.of(JobStageRun.builder().job(job).stage(StageType.MUSIC).status(StageStatus.SUCCESS).build()));

        worker.processMusicStage(
                StageExecutionEvent.builder().jobId(jobId).stage(StageType.MUSIC).attempt(1).build(),
                channel, 11L
        );

        verifyNoInteractions(musicProvider);
        verify(channel).basicAck(11L, false);
    }
}
