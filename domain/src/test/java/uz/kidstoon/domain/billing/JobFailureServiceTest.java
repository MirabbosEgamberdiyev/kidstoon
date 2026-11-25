package uz.kidstoon.domain.billing;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.StageType;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.JobStageRunRepository;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.domain.state.JobStateMachine;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JobFailureServiceTest {

    @Mock private VideoJobRepository videoJobRepository;
    @Mock private JobStageRunRepository stageRunRepository;
    @Mock private CreditService creditService;
    @Mock private OutboxService outboxService;
    @Mock private NotificationRepository notificationRepository;

    private JobFailureService jobFailureService;

    @BeforeEach
    void setUp() {
        jobFailureService = new JobFailureService(
                videoJobRepository, stageRunRepository, new JobStateMachine(),
                creditService, outboxService, notificationRepository, new ObjectMapper()
        );
    }

    @Test
    @DisplayName("P1-14: failAndRefund transitions job to FAILED, refunds credits once, publishes SSE event, and notifies owner")
    void shouldFailAndRefundCreditsIdempotently() {
        UUID tenantId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("Studio").build();
        tenant.setId(tenantId);

        AppUser user = AppUser.builder().email("creator@kidstoon.uz").build();
        user.setId(UUID.randomUUID());

        UUID jobId = UUID.randomUUID();
        VideoJob job = VideoJob.builder()
                .tenant(tenant)
                .createdBy(user)
                .topic("Magic \"Fox\" Test")
                .status(JobStatus.IMAGES_READY)
                .currentStage(StageType.CLIPS)
                .creditsReserved(15L)
                .creditsCharged(0L)
                .build();
        job.setId(jobId);

        when(videoJobRepository.findByIdWithLock(jobId)).thenReturn(Optional.of(job));
        when(videoJobRepository.save(any(VideoJob.class))).thenAnswer(inv -> inv.getArgument(0));

        VideoJob firstResult = jobFailureService.failAndRefund(jobId, StageType.CLIPS, "SYS_500", "Kling timeout");

        assertThat(firstResult.getStatus()).isEqualTo(JobStatus.FAILED);
        assertThat(firstResult.getCreditsReserved()).isZero();
        verify(creditService, times(1)).refundCredits(tenantId, jobId, 15L, "Kling timeout");
        verify(outboxService, times(1)).publish(eq("VideoJob"), eq(jobId.toString()), eq("JobStatusChangedEvent"), any());
        verify(notificationRepository, times(1)).save(any(Notification.class));

        // Second call must NOT double-refund or double-notify
        jobFailureService.failAndRefund(jobId, StageType.CLIPS, "SYS_500", "Kling timeout");
        verify(creditService, times(1)).refundCredits(any(), any(), anyLong(), any());
        verify(notificationRepository, times(1)).save(any(Notification.class));
    }
}
