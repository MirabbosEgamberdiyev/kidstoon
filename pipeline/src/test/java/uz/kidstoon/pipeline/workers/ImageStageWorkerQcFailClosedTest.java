package uz.kidstoon.pipeline.workers;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.events.StageExecutionEvent;
import uz.kidstoon.common.messaging.StageRetryDispatcher;
import uz.kidstoon.domain.billing.JobFailureService;
import uz.kidstoon.domain.billing.StageExecutionCoordinator;
import uz.kidstoon.domain.entity.Script;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.ScriptRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.VisionQcResult;
import uz.kidstoon.storage.service.StorageService;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ImageStageWorkerQcFailClosedTest {

    @Mock private VideoJobRepository jobRepository;
    @Mock private ScriptRepository scriptRepository;
    @Mock private AssetRepository assetRepository;
    @Mock private JobStageRunRepository stageRunRepository;
    @Mock private ImageProvider imageProvider;
    @Mock private LlmProvider llmProvider;
    @Mock private StorageService storageService;
    @Mock private OutboxService outboxService;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private JobFailureService jobFailureService;
    @Mock private StageRetryDispatcher retryDispatcher;
    @Mock private Channel channel;

    @Test
    @DisplayName("P0-10: ImageStageWorker must fail closed and reject upload when all 3 Vision QC checks fail")
    void shouldFailClosedWhenVisionQcRejectsAllAttempts() throws Exception {
        ImageStageWorker worker = new ImageStageWorker(
                jobRepository, scriptRepository, assetRepository, stageRunRepository,
                imageProvider, llmProvider, storageService, new JobStateMachine(),
                outboxService, new ObjectMapper(), new TransactionTemplate(transactionManager),
                new StageExecutionCoordinator(jobFailureService, retryDispatcher)
        );

        UUID jobId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("Kids Studio").build();
        tenant.setId(UUID.randomUUID());
        VideoJob job = VideoJob.builder()
                .tenant(tenant)
                .topic("Safe bunnies")
                .languages(List.of("uz"))
                .durationSec(30)
                .status(JobStatus.MUSIC_READY)
                .build();
        job.setId(jobId);

        Script script = Script.builder()
                .job(job)
                .language("uz")
                .jsonPayload("{\"scenes\":[{\"index\":1,\"imagePromptEn\":\"Two happy bunnies in meadow\"}]}")
                .build();
        script.setId(UUID.randomUUID());

        when(jobRepository.findById(jobId)).thenReturn(Optional.of(job));
        when(scriptRepository.findByJobId(jobId)).thenReturn(List.of(script));
        when(stageRunRepository.findFirstByJobIdAndStageAndInputHashAndStatus(any(), any(), any(), any()))
                .thenReturn(Optional.empty());
        when(imageProvider.generateImage(any())).thenReturn(ImageGenerationResult.builder()
                .imageBytes(new byte[]{1, 2, 3})
                .costUsd(BigDecimal.valueOf(0.03))
                .build());
        when(llmProvider.evaluateImageQuality(any(), any())).thenReturn(VisionQcResult.builder()
                .passed(false)
                .kidSafe(false)
                .score(20)
                .feedback("Unsafe elements detected")
                .build());
        when(retryDispatcher.isRetryable(any())).thenReturn(false);

        worker.processImagesStage(
                StageExecutionEvent.builder().jobId(jobId).stage(StageType.IMAGES).attempt(1).build(),
                channel, 99L
        );

        verifyNoInteractions(storageService);
        verify(assetRepository, never()).save(any());
        verify(jobFailureService).failAndRefund(eq(jobId), eq(StageType.IMAGES), anyString(), contains("Vision QC"));
        verify(channel).basicReject(99L, false);
    }
}
