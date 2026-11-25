package uz.kidstoon.providers.video;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.config.WebClientConfig;
import uz.kidstoon.providers.image.MockImageProvider;
import uz.kidstoon.providers.llm.MockLlmProvider;
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;
import uz.kidstoon.providers.music.MockMusicProvider;
import uz.kidstoon.providers.resilience.ProviderHttpSupport;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ProviderProfileAndKlingSafetyTest {

    @Test
    @DisplayName("P0-10: All Mock providers must be restricted to local/test profiles")
    void shouldRestrictAllMockProvidersToLocalAndTestProfiles() {
        for (Class<?> mockClass : new Class<?>[]{
                MockLlmProvider.class, MockImageProvider.class, MockMusicProvider.class, MockVideoProvider.class
        }) {
            Profile profile = mockClass.getAnnotation(Profile.class);
            assertThat(profile)
                    .as("%s must carry @Profile({local, test})", mockClass.getSimpleName())
                    .isNotNull();
            assertThat(Arrays.asList(profile.value())).containsExactlyInAnyOrder("local", "test");
        }
    }

    @Test
    @DisplayName("P0-10 & P1-19: KlingVideoProvider must fail instead of silently falling back when API key is missing")
    void shouldThrowWhenKlingApiKeyMissingInsteadOfSilentFallback() {
        KlingVideoProvider provider = new KlingVideoProvider(WebClient.builder(), new ObjectMapper());
        ReflectionTestUtils.setField(provider, "apiKey", "");

        VideoPromptRequest request = VideoPromptRequest.builder()
                .sourceImageBytes(new byte[]{1, 2, 3})
                .motionPromptEn("Playful puppy")
                .durationSec(5)
                .build();

        assertThatThrownBy(() -> provider.generateVideoClip(request))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("P1-19: KlingVideoProvider streams MP4 > 512 KB without 256 KB Netty buffer overflow")
    void shouldStreamLargeMp4Above256KbBufferLimit() throws Exception {
        byte[] largeMp4 = new byte[768 * 1024]; // 768 KB (> default 256 KB)
        Arrays.fill(largeMp4, (byte) 0x2A);

        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        int port = server.getAddress().getPort();
        String baseUrl = "http://localhost:" + port;

        server.createContext("/videos/image2video", ex -> {
            byte[] json;
            if ("POST".equals(ex.getRequestMethod())) {
                json = "{\"data\":{\"task_id\":\"task-large-1\"}}".getBytes(StandardCharsets.UTF_8);
            } else {
                String pollJson = "{\"data\":{\"task_status\":\"succeed\",\"task_result\":{\"videos\":[{\"url\":\""
                        + baseUrl + "/media/clip.mp4\"}]}}}";
                json = pollJson.getBytes(StandardCharsets.UTF_8);
            }
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(200, json.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(json);
            }
        });
        server.createContext("/media/clip.mp4", ex -> {
            ex.getResponseHeaders().add("Content-Type", "video/mp4");
            ex.sendResponseHeaders(200, largeMp4.length);
            try (OutputStream os = ex.getResponseBody()) {
                os.write(largeMp4);
            }
        });
        server.start();
        try {
            WebClient.Builder configuredBuilder = new WebClientConfig().webClientBuilder(5000, 10, 1);
            KlingVideoProvider provider = new KlingVideoProvider(configuredBuilder, new ObjectMapper());
            ReflectionTestUtils.setField(provider, "apiKey", "test-kling-key");
            ReflectionTestUtils.setField(provider, "pollIntervalMs", 15L);
            ReflectionTestUtils.setField(provider, "pollMaxAttempts", 3);
            ReflectionTestUtils.setField(provider, "webClient", configuredBuilder.clone().baseUrl(baseUrl).build());

            VideoGenerationResult result = provider.generateVideoClip(VideoPromptRequest.builder()
                    .sourceImageBytes(new byte[]{1, 2, 3})
                    .motionPromptEn("Dancing bunnies")
                    .durationSec(5)
                    .build());

            assertThat(result.getVideoBytes()).hasSize(768 * 1024);
            assertThat(result.isFallbackKenBurns()).isFalse();
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("P1-18: ProviderHttpSupport retries 429 honoring Retry-After header and succeeds")
    void shouldRetryHttp429HonoringRetryAfterHeader() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        AtomicInteger calls = new AtomicInteger(0);
        server.createContext("/retry-test", ex -> {
            int n = calls.incrementAndGet();
            if (n == 1) {
                ex.getResponseHeaders().add("Retry-After", "0");
                byte[] err = "rate limited".getBytes(StandardCharsets.UTF_8);
                ex.sendResponseHeaders(429, err.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(err);
                }
            } else {
                byte[] ok = "{\"ok\":true}".getBytes(StandardCharsets.UTF_8);
                ex.getResponseHeaders().add("Content-Type", "application/json");
                ex.sendResponseHeaders(200, ok.length);
                try (OutputStream os = ex.getResponseBody()) {
                    os.write(ok);
                }
            }
        });
        server.start();
        try {
            WebClient client = WebClient.builder().baseUrl("http://localhost:" + server.getAddress().getPort()).build();
            String body = ProviderHttpSupport.executeWithRetry("test429", () ->
                    client.get().uri("/retry-test").retrieve().bodyToMono(String.class).block());
            assertThat(body).isEqualTo("{\"ok\":true}");
            assertThat(calls.get()).isEqualTo(2);
        } finally {
            server.stop(0);
        }
    }
}
