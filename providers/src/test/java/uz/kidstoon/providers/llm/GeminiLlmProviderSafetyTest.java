package uz.kidstoon.providers.llm;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;

import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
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
            byte[] err = "{\"error\":\"upstream outage\"}".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(500, err.length);
            try (OutputStream os = exchange.getResponseBody()) {
                os.write(err);
            }
        });
        server.start();
        try {
            WebClient.Builder builder = WebClient.builder();
            GeminiLlmProvider provider = new GeminiLlmProvider(
                    builder, new ContentSafetyGuard(), new ScriptSchemaValidator(new ObjectMapper()), new ObjectMapper()
            );
            ReflectionTestUtils.setField(provider, "apiKey", "test-gemini-secret-key");
            ReflectionTestUtils.setField(provider, "webClient",
                    builder.baseUrl("http://localhost:" + server.getAddress().getPort()).build());

            assertThatThrownBy(() -> provider.evaluateImageQuality(new byte[]{1, 2, 3}, "Happy bunny"))
                    .isInstanceOf(KidsToonException.class);

            assertThat(capturedKeyHeader.get()).isEqualTo("test-gemini-secret-key");
            assertThat(capturedQuery.get()).isNullOrEmpty();
        } finally {
            server.stop(0);
        }
    }
}
