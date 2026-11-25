package uz.kidstoon.providers.video;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.resilience4j.bulkhead.annotation.Bulkhead;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.Map;

@Slf4j
@Service("klingVideoProvider")
public class KlingVideoProvider implements VideoProvider {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${kidstoon.providers.video.api-key:}")
    private String apiKey;

    public KlingVideoProvider(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder
                .baseUrl("https://api.klingai.com/v1")
                .build();
        this.objectMapper = objectMapper;
    }

    @Override
    public String getProviderName() {
        return "KLING_AI_VIDEO";
    }

    @Override
    @Bulkhead(name = "videoProvider", fallbackMethod = "fallbackToKenBurns")
    public VideoGenerationResult generateVideoClip(VideoPromptRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            return fallbackToKenBurns(request, new IllegalStateException("Kling API key is not configured"));
        }

        log.info("Submitting Image-to-Video task to Kling AI for duration {}s", request.getDurationSec());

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

            // 1. Submit task
            String submitResponse = webClient.post()
                    .uri("/videos/image2video")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

            JsonNode submitNode = objectMapper.readTree(submitResponse);
            String taskId = submitNode.path("data").path("task_id").asText();

            log.info("Kling task submitted with taskId: {}, polling for completion...", taskId);

            // 2. Poll for task completion (max 60 seconds with exponential backoff)
            String videoUrl = pollForVideoUrl(taskId);

            // 3. Download resulting video
            byte[] videoBytes = WebClient.create().get()
                    .uri(videoUrl)
                    .retrieve()
                    .bodyToMono(byte[].class)
                    .block();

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

        } catch (Exception e) {
            log.error("Kling video generation failed, executing Ken Burns fallback", e);
            return fallbackToKenBurns(request, e);
        }
    }

    public VideoGenerationResult fallbackToKenBurns(VideoPromptRequest request, Throwable t) {
        log.warn("Executing automatic Ken Burns pan/zoom fallback for scene: reason={}", t.getMessage());
        return VideoGenerationResult.builder()
                .videoBytes(new byte[0])
                .mimeType("video/mp4")
                .width(request.getWidth() > 0 ? request.getWidth() : 1920)
                .height(request.getHeight() > 0 ? request.getHeight() : 1080)
                .durationMs(request.getDurationSec() * 1000L)
                .costUsd(BigDecimal.ZERO)
                .providerTaskId("kenburns-fallback-" + System.currentTimeMillis())
                .isFallbackKenBurns(true)
                .build();
    }

    private String pollForVideoUrl(String taskId) throws Exception {
        int maxAttempts = 20;
        int delayMs = 3000;

        for (int i = 0; i < maxAttempts; i++) {
            Thread.sleep(delayMs);

            String statusResponse = webClient.get()
                    .uri("/videos/image2video/" + taskId)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + apiKey)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();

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
