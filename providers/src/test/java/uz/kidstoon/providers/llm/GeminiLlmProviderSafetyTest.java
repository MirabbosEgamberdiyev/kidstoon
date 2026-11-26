package uz.kidstoon.providers.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiLlmProviderSafetyTest {

    @Test
    @DisplayName("P0-10: evaluateImageQuality must fail closed when GEMINI_API_KEY is missing")
    void shouldFailClosedVisionQcWhenApiKeyMissing() {
        GeminiLlmProvider provider = new GeminiLlmProvider(
                WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper()
        );
        ReflectionTestUtils.setField(provider, "apiKey", "");

        assertThatThrownBy(() -> provider.evaluateImageQuality(new byte[]{1, 2, 3}, "Happy bunny"))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("P0-10: generateScript must fail closed (never return mock JSON) when GEMINI_API_KEY is missing")
    void shouldFailClosedGenerateScriptWhenApiKeyMissing() {
        GeminiLlmProvider provider = new GeminiLlmProvider(
                WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper()
        );
        ReflectionTestUtils.setField(provider, "apiKey", "");

        ScriptPromptRequest request = ScriptPromptRequest.builder()
                .topic("Happy bunny")
                .languages(List.of("uz"))
                .durationSec(30)
                .build();

        assertThatThrownBy(() -> provider.generateScript(request))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("P0-10: evaluateImageQuality must fail closed on upstream API 500 error")
    void shouldFailClosedVisionQcOnUpstreamHttpError() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        AtomicReference<String> capturedQuery = new AtomicReference<>();
        AtomicReference<String> capturedKeyHeader = new AtomicReference<>();
        server.createContext("/", exchange -> {
            capturedQuery.set(exchange.getRequestURI().getRawQuery());
            capturedKeyHeader.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            byte[] err = "{\"error\":{\"message\":\"upstream outage\",\"status\":\"INTERNAL\"}}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, err.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(err);
            }
        });
        server.start();
        try {
            WebClient.Builder builder = WebClient.builder();
            GeminiLlmProvider provider = new GeminiLlmProvider(
                    builder, new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper(),
                    "http://localhost:" + server.getAddress().getPort()
            );
            ReflectionTestUtils.setField(provider, "apiKey", "test-gemini-secret-key");

            assertThatThrownBy(() -> provider.evaluateImageQuality(new byte[]{1, 2, 3}, "Happy bunny"))
                    .isInstanceOf(KidsToonException.class)
                    .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.NETWORK_TIMEOUT));

            assertThat(capturedKeyHeader.get()).isEqualTo("test-gemini-secret-key");
            assertThat(capturedQuery.get()).isNullOrEmpty();
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Should fail fast on 401/403 invalid API key without repeating JSON repair loop")
    void shouldFailFastOnInvalidApiKey() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        AtomicInteger callCount = new AtomicInteger();
        server.createContext("/", exchange -> {
            callCount.incrementAndGet();
            byte[] err = "{\"error\":{\"code\":403,\"message\":\"API key invalid\",\"status\":\"PERMISSION_DENIED\"}}"
                    .getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(403, err.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(err);
            }
        });
        server.start();
        try {
            GeminiLlmProvider provider = new GeminiLlmProvider(
                    WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper(),
                    "http://localhost:" + server.getAddress().getPort()
            );
            ReflectionTestUtils.setField(provider, "apiKey", "bad-key");
            ReflectionTestUtils.setField(provider, "fallbackModels", "gemini-flash-lite-latest");

            assertThatThrownBy(() -> provider.generateText("sys", "Hello"))
                    .isInstanceOf(KidsToonException.class)
                    .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.ACCESS_DENIED));
            assertThat(callCount.get()).isEqualTo(1);
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Should concatenate multipart response text, ignore thought parts, and parse usageMetadata")
    void shouldParseMultipartTextIgnoreThoughtPartsAndUsage() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            String body = """
                    {
                      "candidates": [{
                        "content": {
                          "parts": [
                            {"text": "hidden thinking", "thought": true},
                            {"text": "Salom "},
                            {"text": "dunyo!", "thoughtSignature": "abc"}
                          ]
                        },
                        "finishReason": "STOP"
                      }],
                      "usageMetadata": {"promptTokenCount": 12, "candidatesTokenCount": 8, "totalTokenCount": 20},
                      "modelVersion": "gemini-flash-latest"
                    }
                    """;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            GeminiLlmProvider provider = new GeminiLlmProvider(
                    WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper(),
                    "http://localhost:" + server.getAddress().getPort()
            );
            ReflectionTestUtils.setField(provider, "apiKey", "valid-test-key");

            AiTextGenerationResult result = provider.generateText("Be friendly", "Say hi");
            assertThat(result.getText()).isEqualTo("Salom dunyo!");
            assertThat(result.getPromptTokens()).isEqualTo(12);
            assertThat(result.getCandidateTokens()).isEqualTo(8);
            assertThat(result.getTotalTokens()).isEqualTo(20);
            assertThat(result.getModelUsed()).isEqualTo("gemini-flash-latest");
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Should fall back to configured secondary flash model when primary returns 503 overload")
    void shouldFallbackModelOn503AndParseSafetyAndVision() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        List<String> paths = new ArrayList<>();
        server.createContext("/", exchange -> {
            String path = exchange.getRequestURI().getPath();
            paths.add(path);
            if (path.contains("gemini-flash-latest")) {
                byte[] err = "{\"error\":{\"code\":503,\"message\":\"High demand\",\"status\":\"UNAVAILABLE\"}}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(503, err.length);
                try (OutputStream os = exchange.getResponseBody()) {
                    os.write(err);
                }
                return;
            }
            String ok = """
                    {
                      "candidates": [{
                        "content": {
                          "parts": [{"text": "{\\"safe\\": true, \\"category\\": \\"NONE\\", \\"containsBrandOrCharacterNames\\": false, \\"containsScaryOrViolentContent\\": false, \\"flaggedTerms\\": [], \\"explanation\\": \\"Kid safe\\"}"}]
                        },
                        "finishReason": "STOP"
                      }],
                      "usageMetadata": {"promptTokenCount": 10, "candidatesTokenCount": 10, "totalTokenCount": 20},
                      "modelVersion": "gemini-3.5-flash-lite"
                    }
                    """;
            byte[] bytes = ok.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            GeminiLlmProvider provider = new GeminiLlmProvider(
                    WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper(),
                    "http://localhost:" + server.getAddress().getPort()
            );
            ReflectionTestUtils.setField(provider, "apiKey", "valid-test-key");
            ReflectionTestUtils.setField(provider, "model", "gemini-flash-latest");
            ReflectionTestUtils.setField(provider, "fallbackModels", "gemini-flash-lite-latest");

            ModerationResult mod = provider.moderateContentWithAi("Little red bus sings happily");
            assertThat(mod.isSafe()).isTrue();
            assertThat(paths).anyMatch(p -> p.contains("gemini-flash-latest"));
            assertThat(paths).anyMatch(p -> p.contains("gemini-flash-lite-latest"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    @DisplayName("Should reject safety-blocked Gemini candidates with PROMPT_SAFETY_VIOLATION")
    void shouldMapSafetyFinishReason() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(0), 0);
        server.createContext("/", exchange -> {
            String body = """
                    {
                      "candidates": [{"finishReason": "SAFETY"}]
                    }
                    """;
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, bytes.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(bytes);
            }
        });
        server.start();
        try {
            GeminiLlmProvider provider = new GeminiLlmProvider(
                    WebClient.builder(), new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper(),
                    "http://localhost:" + server.getAddress().getPort()
            );
            ReflectionTestUtils.setField(provider, "apiKey", "valid-test-key");

            assertThatThrownBy(() -> provider.generateText("sys", "test"))
                    .isInstanceOf(KidsToonException.class)
                    .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.PROMPT_SAFETY_VIOLATION));
        } finally {
            server.stop(0);
        }
    }
}
