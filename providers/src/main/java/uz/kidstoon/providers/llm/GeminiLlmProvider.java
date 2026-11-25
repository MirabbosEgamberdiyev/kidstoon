package uz.kidstoon.providers.llm;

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
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;
import uz.kidstoon.providers.resilience.ProviderHttpSupport;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;
import java.util.Map;

@Slf4j
@Service("geminiLlmProvider")
public class GeminiLlmProvider implements LlmProvider {

    @Override
    public String getProviderName() {
        return "GOOGLE_GEMINI";
    }

    private final WebClient webClient;
    private final ContentSafetyGuard safetyGuard;
    private final ScriptSchemaValidator schemaValidator;
    private final ObjectMapper objectMapper;

    @Value("${kidstoon.providers.llm.model:gemini-2.0-flash}")
    private String model;

    @Value("${kidstoon.providers.llm.api-key:}")
    private String apiKey;

    public GeminiLlmProvider(
            WebClient.Builder webClientBuilder,
            ContentSafetyGuard safetyGuard,
            ScriptSchemaValidator schemaValidator,
            ObjectMapper objectMapper
    ) {
        this.webClient = webClientBuilder
                .baseUrl("https://generativelanguage.googleapis.com/v1beta")
                .build();
        this.safetyGuard = safetyGuard;
        this.schemaValidator = schemaValidator;
        this.objectMapper = objectMapper;
    }

    @Override
    public ScriptGenerationResult generateScript(ScriptPromptRequest request) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, "GEMINI_API_KEY is not configured");
        }
        log.info("Generating script via Gemini for topic: '{}', languages: {}", request.getTopic(), request.getLanguages());

        // 1. Initial Prompt Guard Check
        safetyGuard.validateOrThrow(request.getTopic());

        String systemPrompt = buildSystemPrompt(request);
        String userPrompt = buildUserPrompt(request);

        int maxAttempts = 3;
        String currentPrompt = userPrompt;
        String lastErrors = "";

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            log.info("Calling Gemini API (Attempt {}/{})", attempt, maxAttempts);

            try {
                String responseJson = callGeminiGenerateContent(systemPrompt, currentPrompt);
                String extractedJson = extractJsonText(responseJson);

                // Run safety guard on the output
                safetyGuard.validateOrThrow(extractedJson);

                // Run strict schema and business validation
                List<String> validationErrors = schemaValidator.validate(extractedJson, request.getDurationSec());
                if (validationErrors.isEmpty()) {
                    log.info("Script successfully generated and validated on attempt {}", attempt);
                    return ScriptGenerationResult.builder()
                            .jsonPayload(extractedJson)
                            .validated(true)
                            .schemaVersion("1.0")
                            .costUsd(new BigDecimal("0.0050"))
                            .promptTokens(1200)
                            .candidateTokens(2500)
                            .build();
                }

                lastErrors = String.join("\n- ", validationErrors);
                log.warn("Gemini output failed validation on attempt {}:\n{}", attempt, lastErrors);

                // Feed errors back to Gemini for auto-correction
                currentPrompt = String.format(
                        "Your previous JSON output had the following validation errors:\n- %s\n\n" +
                                "Fix all errors strictly, ensure all scene timings are contiguous, " +
                                "and output ONLY the valid JSON conforming strictly to the schema.",
                        lastErrors
                );

            } catch (KidsToonException kex) {
                if (kex.getErrorCode() == ErrorCode.PROMPT_SAFETY_VIOLATION) {
                    throw kex;
                }
                log.error("Gemini API call failed on attempt {}", attempt, kex);
                if (attempt == maxAttempts) {
                    throw kex;
                }
            } catch (Exception e) {
                log.error("Gemini API call failed on attempt {}", attempt, e);
                if (attempt == maxAttempts) {
                    throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, "Gemini script generation failed: " + e.getMessage(), e);
                }
            }
        }

        throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, "Script failed validation after " + maxAttempts + " attempts: " + lastErrors);
    }

    @Override
    public VisionQcResult evaluateImageQuality(byte[] imageBytes, String expectedDescriptionEn) {
        log.info("Evaluating image quality via Gemini Vision QC");

        if (apiKey == null || apiKey.isBlank()) {
            throw new KidsToonException(
                    ErrorCode.IMAGE_GENERATION_FAILED,
                    "GEMINI_API_KEY is not configured — Vision QC failing closed"
            );
        }

        try {
            String base64Image = Base64.getEncoder().encodeToString(imageBytes);
            String prompt = """
                    You are a strict QA inspector for toddler cartoon animations (ages 2-6).
                    Analyze this image against the expected scene description:
                    "%s"
                    
                    Return a JSON object with:
                    {
                      "charactersPresentAndAccurate": boolean,
                      "noTextOrWatermark": boolean,
                      "kidSafe": boolean,
                      "score": integer (0 to 100),
                      "passed": boolean,
                      "feedback": string
                    }
                    Only mark passed=true if score >= 80, characters are present, no text/logos exist, and it is 100%% kid safe.
                    """.formatted(expectedDescriptionEn);

            Map<String, Object> body = Map.of(
                    "contents", List.of(Map.of(
                            "parts", List.of(
                                    Map.of("text", prompt),
                                    Map.of("inline_data", Map.of(
                                            "mime_type", "image/png",
                                            "data", base64Image
                                    ))
                            )
                    )),
                    "generationConfig", Map.of(
                            "responseMimeType", "application/json"
                    )
            );

            String response = ProviderHttpSupport.executeWithRetry("geminiVisionQc", () ->
                    webClient.post()
                            .uri("/models/" + model + ":generateContent")
                            .header("x-goog-api-key", apiKey)
                            .contentType(MediaType.APPLICATION_JSON)
                            .bodyValue(body)
                            .retrieve()
                            .bodyToMono(String.class)
                            .block(java.time.Duration.ofSeconds(60))
            );

            String jsonText = extractJsonText(response);
            JsonNode qcNode = objectMapper.readTree(jsonText);

            boolean passed = qcNode.path("passed").asBoolean(false);
            boolean kidSafe = qcNode.path("kidSafe").asBoolean(false);
            boolean charsOk = qcNode.path("charactersPresentAndAccurate").asBoolean(false);
            boolean noText = qcNode.path("noTextOrWatermark").asBoolean(false);
            int score = qcNode.path("score").asInt(0);

            return VisionQcResult.builder()
                    .passed(passed && kidSafe && noText && score >= 80)
                    .score(score)
                    .charactersPresentAndAccurate(charsOk)
                    .noTextOrWatermark(noText)
                    .kidSafe(kidSafe)
                    .feedback(qcNode.path("feedback").asText("Quality check completed"))
                    .build();

        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            log.error("Failed to execute Gemini Vision QC call — failing closed", e);
            throw new KidsToonException(
                    ErrorCode.IMAGE_GENERATION_FAILED,
                    "Vision QC unavailable — failing closed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public ModerationResult moderateContent(String text) {
        return safetyGuard.checkContent(text);
    }

    private String callGeminiGenerateContent(String systemInstruction, String userPrompt) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, "GEMINI_API_KEY is not configured");
        }

        Map<String, Object> body = Map.of(
                "system_instruction", Map.of(
                        "parts", List.of(Map.of("text", systemInstruction))
                ),
                "contents", List.of(Map.of(
                        "parts", List.of(Map.of("text", userPrompt))
                )),
                "generationConfig", Map.of(
                        "responseMimeType", "application/json",
                        "temperature", 0.7,
                        "maxOutputTokens", 8192
                )
        );

        return ProviderHttpSupport.executeWithRetry("geminiGenerateContent", () ->
                webClient.post()
                        .uri("/models/" + model + ":generateContent")
                        .header("x-goog-api-key", apiKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .bodyValue(body)
                        .retrieve()
                        .bodyToMono(String.class)
                        .block(java.time.Duration.ofSeconds(60))
        );
    }

    private String extractJsonText(String rawResponse) {
        try {
            JsonNode root = objectMapper.readTree(rawResponse);
            JsonNode candidates = root.path("candidates");
            if (candidates.isArray() && !candidates.isEmpty()) {
                JsonNode parts = candidates.get(0).path("content").path("parts");
                if (parts.isArray() && !parts.isEmpty()) {
                    String text = parts.get(0).path("text").asText();
                    return cleanJsonString(text);
                }
            }
            return cleanJsonString(rawResponse);
        } catch (Exception e) {
            return cleanJsonString(rawResponse);
        }
    }

    private String cleanJsonString(String text) {
        String trimmed = text.trim();
        if (trimmed.startsWith("```json")) {
            trimmed = trimmed.substring(7);
        } else if (trimmed.startsWith("```")) {
            trimmed = trimmed.substring(3);
        }
        if (trimmed.endsWith("```")) {
            trimmed = trimmed.substring(0, trimmed.length() - 3);
        }
        return trimmed.trim();
    }

    private String buildSystemPrompt(ScriptPromptRequest request) {
        return """
                You are a world-class children's educational content creator, lyricist, and cartoon storyboard artist.
                Your task is to write a delightful, educational, and joyful musical cartoon script for preschool toddlers aged 2-6.
                
                MANDATORY RULES:
                1. Target audience: Preschool children (ages 2-6). Use very simple, warm vocabulary.
                2. Repetitive, catchy onomatopoeia is REQUIRED ("bip-bip", "vrum-vrum", "dini-dini", "la-la-la", "chug-chug").
                3. Total duration: %d seconds. Structure into 6 to 8 contiguous scenes covering the exact timeline from 0 to %d seconds.
                4. Song Lyrics: Must have tagged sections: [Intro], [Verse 1], [Chorus], [Verse 2], [Chorus], [Outro].
                5. Consistent Characters: Every scene's `imagePromptEn` MUST contain each present character's full `visualDescriptionEn` verbatim, followed by the style suffix: "%s".
                6. CHILD SAFETY & COMPLIANCE:
                   - NO real people, NO copyrighted characters (e.g. Disney, Peppa, Cocomelon).
                   - NO violence, NO blood, NO weapons, NO scary faces or monsters.
                   - NO dangerous behavior shown as fun (e.g. crossing road alone, playing with sockets or fire).
                7. STABLE JSON FORMAT: Output MUST strictly follow the JSON schema.
                """.formatted(request.getDurationSec(), request.getDurationSec(), request.getStyleSuffix());
    }

    private String buildUserPrompt(ScriptPromptRequest request) {
        return """
                Create a full musical cartoon script on topic: "%s"
                Primary language(s): %s
                Music style: %s
                Total duration: %d seconds
                Negative prompt to respect: "%s"
                """.formatted(
                request.getTopic(),
                String.join(", ", request.getLanguages()),
                request.getMusicStyle(),
                request.getDurationSec(),
                request.getNegativePrompt()
        );
    }
}
