package uz.kidstoon.youtube.upload;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.config.YouTubeProperties;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ResumableUploaderReliabilityTest {

    @Mock private QuotaManager quotaManager;
    @Mock private GoogleOAuthService oAuthService;
    @Mock private StorageService storageService;
    @Mock private DistributionTargetRepository targetRepository;

    private ResumableUploader uploader;
    private DistributionTarget target;

    @BeforeEach
    void setUp() {
        uploader = new ResumableUploader(
                new YouTubeProperties(),
                quotaManager,
                oAuthService,
                storageService,
                targetRepository,
                new YouTubeErrorClassifier(new ObjectMapper()),
                new ObjectMapper()
        );

        YouTubeAccount account = YouTubeAccount.builder()
                .gcpProjectId("gcp-proj-1")
                .email("kidstoon@uz")
                .build();
        YouTubeChannel channel = YouTubeChannel.builder()
                .account(account)
                .channelId("UC123")
                .title("KidsToon")
                .build();
        target = DistributionTarget.builder()
                .channel(channel)
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .title("Valid Kids Cartoon Title")
                .madeForKids(true)
                .status(DistributionStatus.QUEUED)
                .uploadSessionUri("http://localhost:9/session")
                .build();
        target.setId(UUID.randomUUID());
    }

    @Test
    @DisplayName("Releases reserved quota when upload fails before YouTube video ID completes")
    void shouldReleaseQuotaWhenUploadFails() {
        when(quotaManager.reserveQuota("gcp-proj-1", "videos.insert")).thenReturn(true);
        when(oAuthService.getFreshAccessToken(any())).thenThrow(new KidsToonException(ErrorCode.NETWORK_TIMEOUT, "OAuth 503"));

        assertThatThrownBy(() -> uploader.uploadVideo(target, "tenants/1/video.mp4"))
                .isInstanceOf(KidsToonException.class);

        verify(quotaManager).releaseQuota("gcp-proj-1", "videos.insert");
    }

    @Test
    @DisplayName("Rejects upload if madeForKids=false (COPPA compliance) without consuming quota")
    void shouldRejectNonMadeForKidsBeforeReservingQuota() {
        target.setMadeForKids(false);

        assertThatThrownBy(() -> uploader.uploadVideo(target, "tenants/1/video.mp4"))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.YT_INVALID_METADATA));

        verifyNoInteractions(quotaManager);
    }
}
