package uz.kidstoon.youtube;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.github.tomakehurst.wiremock.WireMockServer;
import com.github.tomakehurst.wiremock.client.WireMock;
import com.github.tomakehurst.wiremock.core.WireMockConfiguration;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.youtube.auth.GoogleOAuthService;
import uz.kidstoon.youtube.config.YouTubeProperties;
import uz.kidstoon.youtube.error.YouTubeErrorClassifier;
import uz.kidstoon.youtube.quota.QuotaManager;
import uz.kidstoon.youtube.upload.ResumableUploader;

import java.util.UUID;

import static com.github.tomakehurst.wiremock.client.WireMock.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

class YouTubeWireMockTest {

    private static WireMockServer wireMockServer;

    private YouTubeProperties properties;
    private QuotaManager quotaManager;
    private GoogleOAuthService oAuthService;
    private StorageService storageService;
    private DistributionTargetRepository targetRepository;
    private YouTubeErrorClassifier errorClassifier;
    private ObjectMapper objectMapper;

    private ResumableUploader resumableUploader;

    @BeforeAll
    static void startWireMock() {
        wireMockServer = new WireMockServer(WireMockConfiguration.wireMockConfig().dynamicPort());
        wireMockServer.start();
        WireMock.configureFor("localhost", wireMockServer.port());
    }

    @AfterAll
    static void stopWireMock() {
        if (wireMockServer != null) {
            wireMockServer.stop();
        }
    }

    @BeforeEach
    void setUp() {
        wireMockServer.resetAll();

        properties = new YouTubeProperties();
        properties.setUploadChunkSizeMb(1); // 1 MB chunks for test

        quotaManager = Mockito.mock(QuotaManager.class);
        oAuthService = Mockito.mock(GoogleOAuthService.class);
        storageService = Mockito.mock(StorageService.class);
        targetRepository = Mockito.mock(DistributionTargetRepository.class);
        objectMapper = new ObjectMapper();
        errorClassifier = new YouTubeErrorClassifier(objectMapper);

        when(quotaManager.reserveQuota(anyString(), anyString())).thenReturn(true);
        when(oAuthService.getFreshAccessToken(any())).thenReturn("ya29.test_valid_access_token");

        resumableUploader = new ResumableUploader(
                properties,
                quotaManager,
                oAuthService,
                storageService,
                targetRepository,
                errorClassifier,
                objectMapper
        );
    }

    @Test
    @DisplayName("Should successfully upload video chunks to WireMock session URI and return completed YouTube Video ID")
    void shouldUploadVideoThroughResumableSession() {
        String sessionPath = "/upload/session/" + UUID.randomUUID();
        String sessionUrl = wireMockServer.baseUrl() + sessionPath;

        // Stub offset check (initial check returns 0)
        wireMockServer.stubFor(put(urlEqualTo(sessionPath))
                .withHeader("Content-Range", containing("bytes */"))
                .willReturn(aResponse()
                        .withStatus(308)
                        .withHeader("Range", "bytes=0--1")));

        // Stub chunk upload completion returning YouTube Video resource
        wireMockServer.stubFor(put(urlEqualTo(sessionPath))
                .withHeader("Content-Range", containing("bytes 0-"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "id": "yt_video_uploaded_9999",
                                  "snippet": { "title": "KidsToon Episode 1" },
                                  "status": { "uploadStatus": "uploaded" }
                                }
                                """)));

        byte[] sampleVideo = new byte[512 * 1024]; // 512 KB video
        when(storageService.downloadBytes("videos/test.mp4")).thenReturn(sampleVideo);

        YouTubeAccount account = YouTubeAccount.builder()
                .gcpProjectId("test-gcp-project")
                .email("creator@kidstoon.uz")
                .displayName("KidsToon Creator")
                .build();

        YouTubeChannel channel = YouTubeChannel.builder()
                .account(account)
                .channelId("UC_TEST_CHANNEL")
                .title("KidsToon TV")
                .build();

        DistributionTarget target = DistributionTarget.builder()
                .channel(channel)
                .format(VideoFormat.LANDSCAPE_16_9)
                .language("uz")
                .title("Quvnoq alifbo")
                .uploadSessionUri(sessionUrl)
                .status(DistributionStatus.QUEUED)
                .idempotencyKey(UUID.randomUUID().toString())
                .build();
        target.setId(UUID.randomUUID());

        // Execute real ResumableUploader
        String videoId = resumableUploader.uploadVideo(target, "videos/test.mp4");

        assertThat(videoId).isEqualTo("yt_video_uploaded_9999");
        wireMockServer.verify(putRequestedFor(urlEqualTo(sessionPath)));
    }

    @Test
    @DisplayName("Should handle 308 Resume Incomplete and advance upload offset")
    void shouldHandle308ResumeIncompleteAndAdvance() {
        String sessionPath = "/upload/session/resume-test";
        String sessionUrl = wireMockServer.baseUrl() + sessionPath;

        // Offset check: reports first 256 KB already received
        wireMockServer.stubFor(put(urlEqualTo(sessionPath))
                .withHeader("Content-Range", containing("bytes */"))
                .willReturn(aResponse()
                        .withStatus(308)
                        .withHeader("Range", "bytes=0-262143")));

        // Next chunk upload completes the video
        wireMockServer.stubFor(put(urlEqualTo(sessionPath))
                .withHeader("Content-Range", containing("bytes 262144-"))
                .willReturn(aResponse()
                        .withStatus(200)
                        .withHeader("Content-Type", "application/json")
                        .withBody("""
                                {
                                  "id": "yt_video_resumed_8888",
                                  "status": { "uploadStatus": "uploaded" }
                                }
                                """)));

        byte[] sampleVideo = new byte[512 * 1024]; // 512 KB video
        when(storageService.downloadBytes("videos/resume.mp4")).thenReturn(sampleVideo);

        YouTubeAccount account = YouTubeAccount.builder()
                .gcpProjectId("test-gcp-project")
                .email("creator@kidstoon.uz")
                .displayName("KidsToon Creator")
                .build();

        YouTubeChannel channel = YouTubeChannel.builder()
                .account(account)
                .channelId("UC_RESUME_CHANNEL")
                .title("KidsToon TV")
                .build();

        DistributionTarget target = DistributionTarget.builder()
                .channel(channel)
                .format(VideoFormat.SHORTS_9_16)
                .language("uz")
                .title("Shorts Resume Test")
                .uploadSessionUri(sessionUrl)
                .status(DistributionStatus.UPLOADING)
                .idempotencyKey(UUID.randomUUID().toString())
                .build();
        target.setId(UUID.randomUUID());

        String videoId = resumableUploader.uploadVideo(target, "videos/resume.mp4");

        assertThat(videoId).isEqualTo("yt_video_resumed_8888");
    }
}
