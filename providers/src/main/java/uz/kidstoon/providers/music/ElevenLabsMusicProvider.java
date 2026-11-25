package uz.kidstoon.providers.music;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.model.MusicGenerationResult;
import uz.kidstoon.providers.model.MusicPromptRequest;
import uz.kidstoon.providers.resilience.ProviderHttpSupport;

import java.math.BigDecimal;
import java.time.Duration;
import java.util.Map;

@Slf4j
@Service("elevenLabsMusicProvider")
public class ElevenLabsMusicProvider implements MusicProvider {

    private final WebClient webClient;

    @Value("${kidstoon.providers.music.api-key:}")
    private String apiKey;

    public ElevenLabsMusicProvider(WebClient.Builder webClientBuilder) {
        this.webClient = webClientBuilder
                .baseUrl("https://api.elevenlabs.io/v1")
                .build();
    }

    @Override
    public String getProviderName() {
        return "ELEVEN_LABS_MUSIC";
    }

    @Override
    public MusicGenerationResult generateMusic(MusicPromptRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new KidsToonException(ErrorCode.MUSIC_GENERATION_FAILED, "ElevenLabs API key is missing");
        }

        log.info("Generating music with ElevenLabs Music API (target duration: {}s)", request.getTargetDurationSec());

        try {
            Map<String, Object> body = Map.of(
                    "text", request.getLyrics(),
                    "style", request.getMusicStyleEn(),
                    "duration_seconds", request.getTargetDurationSec()
            );

            byte[] audioBytes = ProviderHttpSupport.executeWithRetry("elevenLabsMusic", () ->
                    webClient.post()
                            .uri("/sound-generation")
                            .header("xi-api-key", apiKey)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .bodyValue(body)
                            .retrieve()
                            .bodyToMono(byte[].class)
                            .block(Duration.ofSeconds(90))
            );

            return MusicGenerationResult.builder()
                    .audioBytes(audioBytes)
                    .vocalStemBytes(audioBytes)
                    .mimeType("audio/mpeg")
                    .actualDurationMs(request.getTargetDurationSec() * 1000L)
                    .costUsd(new BigDecimal("0.1000"))
                    .providerTaskId("elevenlabs-" + System.currentTimeMillis())
                    .build();

        } catch (Exception e) {
            log.error("ElevenLabs music generation failed", e);
            throw new KidsToonException(ErrorCode.MUSIC_GENERATION_FAILED, "ElevenLabs generation failed: " + e.getMessage(), e);
        }
    }
}
