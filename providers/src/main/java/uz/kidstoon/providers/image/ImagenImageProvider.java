package uz.kidstoon.providers.image;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;
import uz.kidstoon.providers.resilience.ProviderHttpSupport;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Slf4j
@Service("imagenImageProvider")
public class ImagenImageProvider implements ImageProvider {

    private final WebClient webClient;
    private final ObjectMapper objectMapper;

    @Value("${kidstoon.providers.image.api-key:}")
    private String apiKey;

    public ImagenImageProvider(WebClient.Builder webClientBuilder, ObjectMapper objectMapper) {
        this.webClient = webClientBuilder
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .build();
        this.objectMapper = objectMapper;
    }

    @Override
    public String getProviderName() {
        return "GOOGLE_IMAGEN_3";
    }

    @Override
    public ImageGenerationResult generateImage(ImagePromptRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new KidsToonException(ErrorCode.IMAGE_GENERATION_FAILED, "Imagen API key is missing");
        }

        log.info("Generating scene image via Google Imagen 3 for prompt snippet: {}",
                request.getPromptEn().substring(0, Math.min(60, request.getPromptEn().length())));

        try {
            Map<String, Object> body = Map.of(
                    "instances", List.of(Map.of(
                            "prompt", request.getPromptEn()
                    )),
                    "parameters", Map.of(
                            "sampleCount", 1,
                            "aspectRatio", "16:9",
                            "negativePrompt", request.getNegativePromptEn() != null ? request.getNegativePromptEn() : "",
                            "outputMimeType", "image/png"
                    )
            );

            String response = ProviderHttpSupport.executeWithRetry("imagenGenerate", () ->
                    webClient.post()
                            .uri("/models/imagen-3.0-generate-002:predict")
                            .header("x-goog-api-key", apiKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(body)
                            .retrieve()
                            .bodyToMono(String.class)
                            .block(java.time.Duration.ofSeconds(60))
            );

            JsonNode root = objectMapper.readTree(response);
            JsonNode predictions = root.path("predictions");
            if (predictions.isArray() && !predictions.isEmpty()) {
                String bytesBase64 = predictions.get(0).path("bytesBase64Encoded").asText();
                byte[] imageBytes = Base64.getDecoder().decode(bytesBase64);

                return ImageGenerationResult.builder()
                        .imageBytes(imageBytes)
                        .mimeType("image/png")
                        .width(request.getWidth() > 0 ? request.getWidth() : 1920)
                        .height(request.getHeight() > 0 ? request.getHeight() : 1080)
                        .seed(request.getSeed())
                        .costUsd(new BigDecimal("0.0300"))
                        .providerTaskId("imagen-" + System.currentTimeMillis())
                        .build();
            }

            throw new KidsToonException(ErrorCode.IMAGE_GENERATION_FAILED, "No image predictions returned by Imagen 3");

        } catch (Exception e) {
            log.error("Imagen image generation failed", e);
            throw new KidsToonException(ErrorCode.IMAGE_GENERATION_FAILED, "Imagen generation failed: " + e.getMessage(), e);
        }
    }
}
