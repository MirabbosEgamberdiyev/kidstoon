package uz.kidstoon.providers.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.config.WebClientConfig;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@EnabledIfEnvironmentVariable(named = "GEMINI_LIVE_TEST", matches = "true")
class GeminiLiveApiIT {

    private GeminiLlmProvider buildLiveProvider(String apiKey, String model, String fallbackModels) {
        ObjectMapper objectMapper = new ObjectMapper();
        WebClient.Builder webClientBuilder = new WebClientConfig().webClientBuilder(10_000, 20, 16);
        ScriptSchemaValidator schemaValidator = new ScriptSchemaValidator(objectMapper);
        schemaValidator.init();

        GeminiLlmProvider provider = new GeminiLlmProvider(
                webClientBuilder,
                new ContentSafetyGuard(),
                schemaValidator,
                objectMapper
        );
        ReflectionTestUtils.setField(provider, "apiKey", apiKey);
        ReflectionTestUtils.setField(provider, "model", model);
        ReflectionTestUtils.setField(provider, "fallbackModels", fallbackModels);
        ReflectionTestUtils.setField(provider, "requestTimeoutSeconds", 20);
        return provider;
    }

    @Test
    @DisplayName("Live Gemini API: Key 1 & Key 2 text generation through gemini-flash-latest endpoint")
    void shouldVerifyBothApiKeysLiveTextGeneration() {
        String key1 = System.getenv("GEMINI_API_KEY");
        String key2 = System.getenv("GEMINI_API_KEY_SECONDARY");
        String model = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-flash-latest");
        String fallbacks = System.getenv().getOrDefault("GEMINI_FALLBACK_MODELS", "gemini-flash-lite-latest");

        assertThat(key1).isNotBlank();
        GeminiLlmProvider p1 = buildLiveProvider(key1, model, fallbacks);
        AiTextGenerationResult res1 = p1.generateText(
                "Answer concisely in 1 sentence in Uzbek.",
                "Bolalar uchun quyosh haqida qisqa quvnoq jumla yozing."
        );
        System.out.println("LIVE_KEY1 model=" + res1.getModelUsed() + " tokens=" + res1.getTotalTokens() + " text=" + res1.getText());
        assertThat(res1.getText()).isNotBlank();
        assertThat(res1.getTotalTokens()).isGreaterThan(0);

        if (key2 != null && !key2.isBlank()) {
            GeminiLlmProvider p2 = buildLiveProvider(key2, model, fallbacks);
            AiTextGenerationResult res2 = p2.generateText(
                    "Answer concisely in 1 sentence.",
                    "Explain how AI works in a few words."
            );
            System.out.println("LIVE_KEY2 model=" + res2.getModelUsed() + " tokens=" + res2.getTotalTokens() + " text=" + res2.getText());
            assertThat(res2.getText()).isNotBlank();
            assertThat(res2.getTotalTokens()).isGreaterThan(0);
        }
    }

    @Test
    @DisplayName("Live Gemini API: structured script generation + JSON Schema + safety validation")
    void shouldGenerateSchemaValidCartoonScriptLive() throws Exception {
        String key1 = System.getenv("GEMINI_API_KEY");
        String model = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-flash-latest");
        String fallbacks = System.getenv().getOrDefault("GEMINI_FALLBACK_MODELS", "gemini-flash-lite-latest");

        GeminiLlmProvider provider = buildLiveProvider(key1, model, fallbacks);
        ScriptPromptRequest request = ScriptPromptRequest.builder()
                .topic("Friendly little yellow bus learning traffic lights on a sunny morning")
                .languages(List.of("uz"))
                .durationSec(60)
                .styleName("Pixar 3D Cartoon")
                .styleSuffix("colorful cute Pixar 3D cartoon style")
                .negativePrompt("scary, dark, violence, text overlay")
                .musicStyle("Joyful toddler nursery rhyme")
                .build();

        ScriptGenerationResult scriptResult = provider.generateScript(request);
        System.out.println("LIVE_SCRIPT validated=" + scriptResult.isValidated()
                + " promptTokens=" + scriptResult.getPromptTokens()
                + " candidateTokens=" + scriptResult.getCandidateTokens()
                + " costUsd=" + scriptResult.getCostUsd());

        assertThat(scriptResult.isValidated()).isTrue();
        assertThat(scriptResult.getPromptTokens()).isGreaterThan(0);
        assertThat(scriptResult.getCandidateTokens()).isGreaterThan(0);

        JsonNode tree = new ObjectMapper().readTree(scriptResult.getJsonPayload());
        assertThat(tree.path("scenes").size()).isBetween(4, 12);
        assertThat(tree.path("characters").size()).isGreaterThanOrEqualTo(1);
    }

    @Test
    @DisplayName("Live Gemini API: AI safety moderation + Vision QC + invalid API key error handling")
    void shouldVerifyLiveModerationVisionQcAndAuthError() throws Exception {
        String key1 = System.getenv("GEMINI_API_KEY");
        String model = System.getenv().getOrDefault("GEMINI_MODEL", "gemini-flash-latest");
        String fallbacks = System.getenv().getOrDefault("GEMINI_FALLBACK_MODELS", "gemini-flash-lite-latest");

        GeminiLlmProvider provider = buildLiveProvider(key1, model, fallbacks);

        // 1. Safe moderation
        ModerationResult safeMod = provider.moderateContentWithAi("Cute happy baby bunny dancing under a bright rainbow");
        System.out.println("LIVE_MOD_SAFE safe=" + safeMod.isSafe() + " reason=" + safeMod.getReason());
        assertThat(safeMod.isSafe()).isTrue();

        // 2. Real PNG image Vision QC
        BufferedImage img = new BufferedImage(320, 180, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = img.createGraphics();
        g.setColor(new Color(135, 206, 235));
        g.fillRect(0, 0, 320, 120);
        g.setColor(new Color(90, 190, 80));
        g.fillRect(0, 120, 320, 60);
        g.setColor(Color.YELLOW);
        g.fillOval(250, 20, 40, 40);
        g.setColor(Color.RED);
        g.fillRoundRect(90, 85, 80, 45, 10, 10);
        g.dispose();
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(img, "png", baos);

        VisionQcResult qcResult = provider.evaluateImageQuality(
                baos.toByteArray(),
                "Simple bright cartoon red bus on green grass under blue sky with yellow sun"
        );
        System.out.println("LIVE_VISION_QC passed=" + qcResult.isPassed() + " score=" + qcResult.getScore()
                + " kidSafe=" + qcResult.isKidSafe() + " feedback=" + qcResult.getFeedback());
        assertThat(qcResult.isKidSafe()).isTrue();
        assertThat(qcResult.getScore()).isBetween(0, 100);

        // 3. Invalid key handling must throw ACCESS_DENIED / VALIDATION_FAILED (never fall back)
        GeminiLlmProvider badProvider = buildLiveProvider("INVALID_TEST_KEY_000", model, fallbacks);
        assertThatThrownBy(() -> badProvider.generateText("Reply OK", "Hi"))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode())
                        .isIn(ErrorCode.ACCESS_DENIED, ErrorCode.VALIDATION_FAILED));
    }
}
