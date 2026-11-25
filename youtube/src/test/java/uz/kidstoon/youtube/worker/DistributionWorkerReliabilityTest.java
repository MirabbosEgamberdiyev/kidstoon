package uz.kidstoon.youtube.worker;

import com.rabbitmq.client.Channel;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.messaging.StageRetryDispatcher;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.billing.JobFailureService;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;
import uz.kidstoon.youtube.guard.AntiDuplicationGuard;
import uz.kidstoon.youtube.upload.PostUploadProcessor;
import uz.kidstoon.youtube.upload.ResumableUploader;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DistributionWorkerReliabilityTest {

    @Mock private DistributionTargetRepository targetRepository;
    @Mock private VideoJobRepository videoJobRepository;
    @Mock private AssetRepository assetRepository;
    @Mock private AntiDuplicationGuard antiDuplicationGuard;
    @Mock private ResumableUploader resumableUploader;
    @Mock private PostUploadProcessor postUploadProcessor;
    @Mock private OutboxService outboxService;
    @Mock private CreditService creditService;
    @Mock private JobFailureService jobFailureService;
    @Mock private StageRetryDispatcher retryDispatcher;
    @Mock private PlatformTransactionManager transactionManager;
    @Mock private Channel channel;

    private DistributionWorker worker;

    @BeforeEach
    void setUp() {
        worker = new DistributionWorker(
                targetRepository,
                videoJobRepository,
                assetRepository,
                antiDuplicationGuard,
                resumableUploader,
                postUploadProcessor,
                new JobStateMachine(),
                outboxService,
                creditService,
                jobFailureService,
                retryDispatcher,
                new TransactionTemplate(transactionManager)
        );
    }

    @Test
    @DisplayName("P0-8: DistributionWorker listener must accept Channel and deliveryTag and use heavyStage container factory")
    void shouldAcceptChannelAndDeliveryTagForManualAck() throws NoSuchMethodException {
        Method method = DistributionWorker.class.getMethod(
                "handleDistribution",
                DistributionTriggerEvent.class,
                Channel.class,
                long.class
        );
        RabbitListener listener = method.getAnnotation(RabbitListener.class);
        assertThat(listener).isNotNull();
        assertThat(listener.ackMode()).isEqualTo("MANUAL");
        assertThat(listener.containerFactory()).isEqualTo("heavyStageRabbitListenerContainerFactory");
    }

    @Test
    @DisplayName("P0-8 & P1-13: youtubeVideoId is committed in separate transaction before postUpload failure")
    void shouldPersistYoutubeVideoIdEvenWhenPostUploadFails() throws Exception {
        UUID tenantId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("Studio").build();
        tenant.setId(tenantId);

        UUID jobId = UUID.randomUUID();
        VideoJob job = VideoJob.builder()
                .tenant(tenant)
                .status(JobStatus.DISTRIBUTING)
                .creditsReserved(10L)
                .build();
        job.setId(jobId);

        YouTubeChannel ytChannel = YouTubeChannel.builder().channelId("UC1").title("Kids").build();
        ytChannel.setId(UUID.randomUUID());

        UUID targetId = UUID.randomUUID();
        DistributionTarget target = DistributionTarget.builder()
                .tenant(tenant)
                .job(job)
                .channel(ytChannel)
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .privacyStatus("public")
                .status(DistributionStatus.PLANNED)
                .attempt(0)
                .build();
        target.setId(targetId);

        Asset renderAsset = Asset.builder()
                .tenant(tenant)
                .job(job)
                .type(AssetType.RENDER)
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .s3Key("tenants/" + tenantId + "/render.mp4")
                .build();

        when(targetRepository.findByIdWithAssociations(targetId)).thenReturn(Optional.of(target));
        when(targetRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(targetRepository.save(any(DistributionTarget.class))).thenAnswer(inv -> inv.getArgument(0));
        when(assetRepository.findFirstByJobIdAndTypeAndFormatAndLanguage(jobId, AssetType.RENDER, VideoFormat.LANDSCAPE_16_9, "uz"))
                .thenReturn(Optional.of(renderAsset));
        when(resumableUploader.uploadVideo(any(), anyString())).thenReturn("yt_vid_999");
        doThrow(new KidsToonException(ErrorCode.YT_FORBIDDEN)).when(postUploadProcessor).processPostUpload(any(), eq("yt_vid_999"));
        when(retryDispatcher.isRetryable(any())).thenReturn(false);
        when(videoJobRepository.findByIdWithLock(jobId)).thenReturn(Optional.of(job));
        when(targetRepository.findByJobId(jobId)).thenReturn(List.of(target));

        worker.handleDistribution(
                DistributionTriggerEvent.builder().targetId(targetId).jobId(jobId).tenantId(tenantId).build(),
                channel, 55L
        );

        assertThat(target.getYoutubeVideoId()).isEqualTo("yt_vid_999");
        assertThat(target.getStatus()).isEqualTo(DistributionStatus.FAILED);
        verify(jobFailureService).failAndRefund(eq(jobId), eq(StageType.DISTRIBUTION), anyString(), anyString());
        verify(channel).basicReject(55L, false);
    }

    @Test
    @DisplayName("P0-8 & P0-9: Quota exceeded pauses target in QUEUED and acks message")
    void shouldQueueAndAckOnQuotaExceeded() throws Exception {
        UUID tenantId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("Studio").build();
        tenant.setId(tenantId);
        VideoJob job = VideoJob.builder().tenant(tenant).status(JobStatus.DISTRIBUTING).build();
        job.setId(UUID.randomUUID());
        UUID targetId = UUID.randomUUID();
        DistributionTarget target = DistributionTarget.builder()
                .tenant(tenant).job(job).format(VideoFormat.LANDSCAPE_16_9).language("uz")
                .status(DistributionStatus.PLANNED).attempt(0).build();
        target.setId(targetId);

        when(targetRepository.findByIdWithAssociations(targetId)).thenReturn(Optional.of(target));
        when(targetRepository.findById(targetId)).thenReturn(Optional.of(target));
        when(targetRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(assetRepository.findFirstByJobIdAndTypeAndFormatAndLanguage(any(), any(), any(), any()))
                .thenReturn(Optional.of(Asset.builder().s3Key("render.mp4").build()));
        when(resumableUploader.uploadVideo(any(), any())).thenThrow(new KidsToonException(ErrorCode.YT_QUOTA_EXCEEDED));

        worker.handleDistribution(
                DistributionTriggerEvent.builder().targetId(targetId).jobId(job.getId()).tenantId(tenantId).build(),
                channel, 77L
        );

        assertThat(target.getStatus()).isEqualTo(DistributionStatus.QUEUED);
        verify(channel).basicAck(77L, false);
        verify(channel, never()).basicReject(anyLong(), anyBoolean());
    }
}
