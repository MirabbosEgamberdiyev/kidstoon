package uz.kidstoon.providers.video;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;
import uz.kidstoon.providers.resilience.ProviderHttpSupport;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Base64;
import java.util.Map;

@Slf4j
@Service("klingVideoProvider")
public class KlingVideoProvider implements VideoProvider {

    private final WebClient webClient;
    private final WebClient downloadWebClient;
    private final ObjectMapper objectMapper;

    @Value("${kidstoon.providers.video.api-key:}")
    private String apiKey;

    @Value("${kidstoon.providers.video.poll-max-attempts:40}")
    private int pollMaxAttempts = 40;

    @Value("${kidstoon.providers.video.poll-interval-ms:5000}")
    private long pollIntervalMs = 5000L;

    @Value("${kidstoon.providers.video.request-timeout-seconds:60}")
    private long requestTimeoutSeconds = 60L;

    public KlingVideoProvider(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder.clone()
                .baseUrl("https://api.klingai.com/v1")
                .build();
        this.downloadWebClient = webClientBuilder.clone().build();
        this.objectMapper = objectMapper;
    }

    @Override
    public String getProviderName() {
        return "KLING_AI_VIDEO";
    }

    @Override
    public VideoGenerationResult generateVideoClip(VideoPromptRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new KidsToonException(
                    ErrorCode.CLIP_GENERATION_FAILED,
                    "Kling API key is not configured — failing closed"
            );
        }

        log.info("Submitting Image-to-Video task to Kling AI for duration {}s", request.getDurationSec());
        Path tempVideoFile = null;

        try {
            String imageBase64 = Base64.getEncoder().encodeToString(request.getSourceImageBytes());

            Map<String, Object> body = Map.of(
                    "model_name", "kling-v1-5",
                    "image", imageBase64,
                    "prompt", request.getMotionPromptEn(),
                    "negative_prompt", request.getNegativePromptEn() != null ? request.getNegativePromptEn() : "",
                    "duration", request.getDurationSec() >= 10 ? 10 : 5,
                    "mode", "std"
            );

            Duration timeout = Duration.ofSeconds(Math.max(5L, requestTimeoutSeconds));
            String submitResponse = ProviderHttpSupport.executeWithRetry("klingSubmit", () ->
                    webClient.post()
                            .uri("/videos/image2video")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(body)
                            .retrieve()
                            .bodyToMono(String.class)
                            .block(timeout)
            );

            JsonNode submitNode = objectMapper.readTree(submitResponse);
            String taskId = submitNode.path("data").path("task_id").asText();
            if (taskId == null || taskId.isBlank()) {
                throw new KidsToonException(ErrorCode.CLIP_GENERATION_FAILED, "Kling response missing task_id");
            }

            log.info("Kling task submitted with taskId: {}, polling for completion...", taskId);

            String videoUrl = pollForVideoUrl(taskId, timeout);

            // Stream large MP4 file cleanly without hitting 256 KB WebClient default codecs limit
            tempVideoFile = Files.createTempFile("kling_clip_" + taskId + "_", ".mp4");
            ProviderHttpSupport.streamDownloadToFile(downloadWebClient, videoUrl, tempVideoFile, Duration.ofSeconds(120));
            byte[] videoBytes = Files.readAllBytes(tempVideoFile);

            return VideoGenerationResult.builder()
                    .videoBytes(videoBytes)
                    .mimeType("video/mp4")
                    .width(request.getWidth() > 0 ? request.getWidth() : 1920)
                    .height(request.getHeight() > 0 ? request.getHeight() : 1080)
                    .durationMs(request.getDurationSec() * 1000L)
                    .costUsd(new BigDecimal("0.2500"))
                    .providerTaskId(taskId)
                    .isFallbackKenBurns(false)
                    .build();

        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            log.error("Kling video generation failed: {}", e.getMessage());
            throw new KidsToonException(
                    ErrorCode.CLIP_GENERATION_FAILED,
                    "Kling video generation failed: " + e.getMessage(),
                    e
            );
        } finally {
            if (tempVideoFile != null) {
                try {
                    Files.deleteIfExists(tempVideoFile);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private String pollForVideoUrl(String taskId, Duration timeout) throws Exception {
        int attempts = Math.max(1, pollMaxAttempts);
        long delayMs = Math.max(10L, pollIntervalMs);

        for (int i = 0; i < attempts; i++) {
            Thread.sleep(delayMs);

            String statusResponse = ProviderHttpSupport.executeWithRetry("klingPoll", () ->
                    webClient.get()
                            .uri("/videos/image2video/" + taskId)
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                            .retrieve()
                            .bodyToMono(String.class)
                            .block(timeout)
            );

            JsonNode statusNode = objectMapper.readTree(statusResponse);
            String taskStatus = statusNode.path("data").path("task_status").asText();

            if ("succeed".equalsIgnoreCase(taskStatus)) {
                return statusNode.path("data").path("task_result").path("videos").get(0).path("url").asText();
            } else if ("failed".equalsIgnoreCase(taskStatus)) {
                String error = statusNode.path("data").path("task_status_msg").asText();
                throw new KidsToonException(ErrorCode.CLIP_GENERATION_FAILED, "Kling task failed: " + error);
            }
        }

        throw new KidsToonException(ErrorCode.NETWORK_TIMEOUT, "Kling video generation task timed out: " + taskId);
    }
}
