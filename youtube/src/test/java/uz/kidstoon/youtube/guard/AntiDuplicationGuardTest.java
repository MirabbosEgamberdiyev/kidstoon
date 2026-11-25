package uz.kidstoon.youtube.guard;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.AuditLogRepository;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.youtube.config.YouTubeProperties;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AntiDuplicationGuardTest {

    @Mock
    private YouTubeProperties properties;

    @Mock
    private DistributionTargetRepository targetRepository;

    @Mock
    private AuditLogRepository auditLogRepository;

    @InjectMocks
    private AntiDuplicationGuard antiDuplicationGuard;

    private VideoJob job;
    private YouTubeChannel channelA;
    private YouTubeChannel channelB;

    @BeforeEach
    void setUp() {
        job = VideoJob.builder().topic("Sehrli qushlar").build();
        job.setId(UUID.randomUUID());

        channelA = YouTubeChannel.builder()
                .title("KidsToon UZ")
                .channelId("UC_CHANNEL_A")
                .build();
        channelA.setId(UUID.randomUUID());

        channelB = YouTubeChannel.builder()
                .title("KidsToon Global")
                .channelId("UC_CHANNEL_B")
                .build();
        channelB.setId(UUID.randomUUID());
    }

    @Test
    @DisplayName("Should block uploading duplicate video with identical format, language, and title across different channels")
    void shouldDetectDuplicateTargetAcrossChannels() {
        when(properties.isAntiDuplicationGuard()).thenReturn(true);

        DistributionTarget target1 = DistributionTarget.builder()
                .job(job)
                .channel(channelA)
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .title("Sehrli Qushlar Epizod 1")
                .status(DistributionStatus.PUBLISHED)
                .build();
        target1.setId(UUID.randomUUID());

        DistributionTarget target2 = DistributionTarget.builder()
                .job(job)
                .channel(channelB) // Different channel!
                .format(VideoFormat.LANDSCAPE_16_9) // Same format!
                .language("uz") // Same language!
                .title("Sehrli Qushlar Epizod 1") // Same title!
                .status(DistributionStatus.QUEUED)
                .build();
        target2.setId(UUID.randomUUID());

        when(targetRepository.findByJobId(job.getId())).thenReturn(List.of(target1, target2));

        assertThatThrownBy(() -> antiDuplicationGuard.validateTarget(target2))
                .isInstanceOf(KidsToonException.class)
                .satisfies(e -> {
                    KidsToonException kte = (KidsToonException) e;
                    org.assertj.core.api.Assertions.assertThat(kte.getErrorCode())
                            .isEqualTo(ErrorCode.DUPLICATE_DISTRIBUTION_DETECTED);
                });
    }

    @Test
    @DisplayName("Should permit multi-channel distribution when languages or formats differ (e.g. UZ landscape vs EN shorts)")
    void shouldAllowDifferentLanguagesOrFormatsAcrossChannels() {
        when(properties.isAntiDuplicationGuard()).thenReturn(true);

        DistributionTarget target1 = DistributionTarget.builder()
                .job(job)
                .channel(channelA)
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .title("Sehrli Qushlar Epizod 1")
                .status(DistributionStatus.PUBLISHED)
                .build();
        target1.setId(UUID.randomUUID());

        DistributionTarget target2 = DistributionTarget.builder()
                .job(job)
                .channel(channelB)
                .format(VideoFormat.SHORTS_9_16) // Different format (Shorts vs Landscape)
                .language("en") // Different language
                .title("Magic Birds Episode 1 #Shorts")
                .status(DistributionStatus.QUEUED)
                .build();
        target2.setId(UUID.randomUUID());

        when(targetRepository.findByJobId(job.getId())).thenReturn(List.of(target1, target2));

        assertThatCode(() -> antiDuplicationGuard.validateTarget(target2)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should bypass check when anti-duplication guard is disabled in config")
    void shouldBypassWhenGuardIsDisabled() {
        when(properties.isAntiDuplicationGuard()).thenReturn(false);

        DistributionTarget target = DistributionTarget.builder().build();
        assertThatCode(() -> antiDuplicationGuard.validateTarget(target)).doesNotThrowAnyException();
    }
}
