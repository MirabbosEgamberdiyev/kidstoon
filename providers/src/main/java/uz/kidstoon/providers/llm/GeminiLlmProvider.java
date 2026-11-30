package uz.kidstoon.providers.llm;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientRequestException;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.guard.ContentSafetyGuard;
import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;
import uz.kidstoon.providers.resilience.ProviderHttpSupport;
import uz.kidstoon.providers.schema.ScriptSchemaValidator;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.TimeoutException;

@Slf4j
@Service("geminiLlmProvider")
public class GeminiLlmProvider implements LlmProvider {

    private static final String DEFAULT_BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    private static final String DEFAULT_MODEL = "gemini-flash-latest";
    private static final BigDecimal INPUT_COST_PER_MILLION = new BigDecimal("0.30");
    private static final BigDecimal OUTPUT_COST_PER_MILLION = new BigDecimal("2.50");
    private static final Set<String> SAFETY_FINISH_REASONS = Set.of("SAFETY", "PROHIBITED_CONTENT", "BLOCKLIST", "SPII");

    private final WebClient webClient;
    private final ContentSafetyGuard safetyGuard;
    private final ScriptSchemaValidator schemaValidator;
    private final ObjectMapper objectMapper;

    @Value("${kidstoon.providers.llm.model:" + DEFAULT_MODEL + "}")
    private String model = DEFAULT_MODEL;

    @Value("${kidstoon.providers.llm.fallback-models:}")
    private String fallbackModels = "";

    @Value("${kidstoon.providers.llm.api-key:}")
    private String apiKey = "";

    @Value("${kidstoon.providers.llm.temperature:0.7}")
    private double temperature = 0.7;

    @Value("${kidstoon.providers.llm.max-output-tokens:8192}")
    private int maxOutputTokens = 8192;

    @Value("${kidstoon.providers.llm.request-timeout-seconds:60}")
    private int requestTimeoutSeconds = 60;

    public GeminiLlmProvider(
            WebClient.Builder webClientBuilder,
            ContentSafetyGuard safetyGuard,
            ScriptSchemaValidator schemaValidator,
            ObjectMapper objectMapper
    ) {
        this(webClientBuilder, safetyGuard, schemaValidator, objectMapper, DEFAULT_BASE_URL);
    }

    @Autowired
    public GeminiLlmProvider(
            WebClient.Builder webClientBuilder,
            ContentSafetyGuard safetyGuard,
            ScriptSchemaValidator schemaValidator,
            ObjectMapper objectMapper,
            @Value("${kidstoon.providers.llm.base-url:" + DEFAULT_BASE_URL + "}") String baseUrl
    ) {
        String effectiveBaseUrl = (baseUrl != null && !baseUrl.isBlank()) ? baseUrl.trim() : DEFAULT_BASE_URL;
        this.webClient = webClientBuilder.baseUrl(effectiveBaseUrl).build();
        this.safetyGuard = safetyGuard;
        this.schemaValidator = schemaValidator;
        this.objectMapper = objectMapper;
    }

    @Override
    public String getProviderName() {
        return "GOOGLE_GEMINI";
    }

    @Override
    public ScriptGenerationResult generateScript(ScriptPromptRequest request) {
        requireConfiguredApiKey(ErrorCode.SCRIPT_VALIDATION_FAILED);
        log.info("Generating script via Gemini ({}) for topic: '{}', languages: {}",
                model, request.getTopic(), request.getLanguages());

        safetyGuard.validateOrThrow(request.getTopic());

        String systemPrompt = buildSystemPrompt(request);
        String userPrompt = buildUserPrompt(request);

        int maxAttempts = 3;
        String currentPrompt = userPrompt;
        String lastErrors = "";

        for (int attempt = 1; attempt <= maxAttempts; attempt++) {
            log.info("Calling Gemini generateScript (attempt {}/{})", attempt, maxAttempts);

            GeminiCallResponse response = invokeGenerateContent(
                    "geminiGenerateScript",
                    buildJsonGenerationBody(systemPrompt, currentPrompt),
                    ErrorCode.SCRIPT_VALIDATION_FAILED
            );

            String extractedJson = cleanJsonString(response.text());

            List<String> validationErrors = schemaValidator.validate(extractedJson, request.getDurationSec());
            if (validationErrors.isEmpty()) {
                safetyGuard.validateOrThrow(extractScriptContentForSafety(extractedJson));
                log.info("Script generated and validated on attempt {} using model '{}'", attempt, response.modelUsed());
                return ScriptGenerationResult.builder()
                        .jsonPayload(extractedJson)
                        .validated(true)
                        .schemaVersion("1.0")
                        .costUsd(calculateCost(response.promptTokens(), response.candidateTokens()))
                        .promptTokens(response.promptTokens())
                        .candidateTokens(response.candidateTokens())
                        .build();
            }

            lastErrors = String.join("\n- ", validationErrors);
            log.warn("Gemini script output failed schema validation on attempt {}:\n{}", attempt, lastErrors);

            currentPrompt = String.format(
                    "Your previous JSON output had the following validation errors:\n- %s\n\n" +
                            "Fix all errors strictly, ensure all scene timings are contiguous from 0 to %d seconds, " +
                            "and output ONLY valid JSON conforming strictly to the schema.",
                    lastErrors, request.getDurationSec()
            );
        }

        throw new KidsToonException(
                ErrorCode.SCRIPT_VALIDATION_FAILED,
                "Script failed validation after " + maxAttempts + " attempts: " + lastErrors
        );
    }

    @Override
    public VisionQcResult evaluateImageQuality(byte[] imageBytes, String expectedDescriptionEn) {
        log.info("Evaluating image quality via Gemini Vision QC ({})", model);
        requireConfiguredApiKey(ErrorCode.IMAGE_GENERATION_FAILED);

        if (imageBytes == null || imageBytes.length == 0) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Image bytes must not be empty for Vision QC");
        }

        String base64Image = Base64.getEncoder().encodeToString(imageBytes);
        String safeDescription = expectedDescriptionEn != null ? expectedDescriptionEn : "Preschool 3D cartoon scene";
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
                """.formatted(safeDescription);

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
                        "responseMimeType", "application/json",
                        "temperature", 0.2
                )
        );

        try {
            GeminiCallResponse response = invokeGenerateContent("geminiVisionQc", body, ErrorCode.IMAGE_GENERATION_FAILED);
            JsonNode qcNode = objectMapper.readTree(cleanJsonString(response.text()));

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
            log.error("Failed to parse Gemini Vision QC response — failing closed", e);
            throw new KidsToonException(
                    ErrorCode.IMAGE_GENERATION_FAILED,
                    "Vision QC invalid response — failing closed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public ModerationResult moderateContent(String text) {
        return safetyGuard.checkContent(text);
    }

    @Override
    public ModerationResult moderateContentWithAi(String text) {
        ModerationResult ruleResult = safetyGuard.checkContent(text);
        if (!ruleResult.isSafe()) {
            return ruleResult;
        }
        if (text == null || text.isBlank()) {
            return ruleResult;
        }

        requireConfiguredApiKey(ErrorCode.PROMPT_SAFETY_VIOLATION);

        String systemPrompt = """
                You are a strict child-safety moderator for preschool cartoon videos (ages 2-6).
                Respond ONLY with JSON matching:
                {"safe": boolean, "category": string, "containsBrandOrCharacterNames": boolean, "containsScaryOrViolentContent": boolean, "flaggedTerms": [string], "explanation": string}
                Flag ANY copyright characters, brands, celebrities, violence, weapons, horror, dangerous stunts, or adult themes.
                """;
        String userPrompt = "Evaluate this preschool cartoon prompt or text for child safety:\n\"\"\"\n" + text + "\n\"\"\"";

        try {
            GeminiCallResponse response = invokeGenerateContent(
                    "geminiSafetyModeration",
                    buildJsonGenerationBody(systemPrompt, userPrompt),
                    ErrorCode.PROMPT_SAFETY_VIOLATION
            );
            JsonNode modNode = objectMapper.readTree(cleanJsonString(response.text()));
            boolean safe = modNode.path("safe").asBoolean(false);
            boolean brand = modNode.path("containsBrandOrCharacterNames").asBoolean(false);
            boolean scary = modNode.path("containsScaryOrViolentContent").asBoolean(false);
            List<String> terms = new ArrayList<>();
            if (modNode.path("flaggedTerms").isArray()) {
                for (JsonNode term : modNode.path("flaggedTerms")) {
                    terms.add(term.asText());
                }
            }
            String category = modNode.path("category").asText(safe ? "NONE" : "AI_POLICY");
            String explanation = modNode.path("explanation").asText(
                    safe ? "Content is safe for children." : "Content flagged by AI child-safety moderation."
            );

            return ModerationResult.builder()
                    .safe(safe)
                    .containsBrandOrCopyright(brand)
                    .containsScaryOrViolentContent(scary)
                    .category(category)
                    .flaggedTerms(terms)
                    .reason(safe ? "Passed rule & AI safety checks" : "AI flagged (" + category + "): " + String.join(", ", terms))
                    .explanation(explanation)
                    .build();
        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            throw new KidsToonException(
                    ErrorCode.PROMPT_SAFETY_VIOLATION,
                    "AI content safety moderation failed — failing closed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public AiTextGenerationResult generateText(String systemInstruction, String userPrompt) {
        if (userPrompt == null || userPrompt.isBlank()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Prompt must not be empty");
        }
        requireConfiguredApiKey(ErrorCode.VALIDATION_FAILED);
        safetyGuard.validateOrThrow(userPrompt);

        long startMs = System.currentTimeMillis();
        Map<String, Object> body = buildTextGenerationBody(systemInstruction, userPrompt);
        GeminiCallResponse response = invokeGenerateContent("geminiGenerateText", body, ErrorCode.NETWORK_TIMEOUT);
        safetyGuard.validateOrThrow(response.text());

        return AiTextGenerationResult.builder()
                .text(response.text())
                .modelUsed(response.modelUsed())
                .promptTokens(response.promptTokens())
                .candidateTokens(response.candidateTokens())
                .totalTokens(response.totalTokens())
                .latencyMs(System.currentTimeMillis() - startMs)
                .costUsd(calculateCost(response.promptTokens(), response.candidateTokens()))
                .build();
    }

    private GeminiCallResponse invokeGenerateContent(String operation, Map<String, Object> body, ErrorCode defaultErrorCode) {
        List<String> candidateModels = resolveCandidateModels();
        Duration timeout = Duration.ofSeconds(Math.max(10, requestTimeoutSeconds));
        Exception lastRetryableError = null;

        for (int i = 0; i < candidateModels.size(); i++) {
            String targetModel = candidateModels.get(i);
            try {
                String rawJson = ProviderHttpSupport.executeWithRetry(operation + "[" + targetModel + "]", () ->
                        webClient.post()
                                .uri("/models/" + targetModel + ":generateContent")
                                .header("x-goog-api-key", apiKey.trim())
                                .contentType(MediaType.APPLICATION_JSON)
                                .bodyValue(body)
                                .retrieve()
                                .bodyToMono(String.class)
                                .block(timeout)
                );
                return parseGeminiResponse(rawJson, targetModel);
            } catch (WebClientResponseException wcre) {
                int status = wcre.getStatusCode().value();
                String apiMessage = extractGoogleErrorMessage(wcre.getResponseBodyAsString());

                if (status == 401 || status == 403) {
                    throw new KidsToonException(
                            ErrorCode.ACCESS_DENIED,
                            "Gemini API authentication failed (HTTP " + status + "): " + apiMessage,
                            wcre
                    );
                }
                if (status == 400) {
                    throw new KidsToonException(
                            ErrorCode.VALIDATION_FAILED,
                            "Gemini API rejected request (HTTP 400): " + apiMessage,
                            wcre
                    );
                }
                boolean allowFallbackModel = (status == 429 || status >= 500 || status == 404) && (i + 1 < candidateModels.size());
                if (allowFallbackModel) {
                    log.warn("Gemini model '{}' returned HTTP {} ({}). Trying fallback model '{}'...",
                            targetModel, status, apiMessage, candidateModels.get(i + 1));
                    lastRetryableError = wcre;
                    continue;
                }
                if (status == 429 || status >= 500) {
                    throw new KidsToonException(
                            ErrorCode.NETWORK_TIMEOUT,
                            "Gemini API unavailable (HTTP " + status + ") on model '" + targetModel + "': " + apiMessage,
                            wcre
                    );
                }
                throw new KidsToonException(
                        defaultErrorCode,
                        "Gemini API error (HTTP " + status + "): " + apiMessage,
                        wcre
                );
            } catch (KidsToonException kex) {
                throw kex;
            } catch (Exception e) {
                if (isTimeoutOrNetworkError(e)) {
                    if (i + 1 < candidateModels.size()) {
                        log.warn("Gemini model '{}' timed out / failed network ({}). Trying fallback model '{}'...",
                                targetModel, e.getMessage(), candidateModels.get(i + 1));
                        lastRetryableError = e;
                        continue;
                    }
                    throw new KidsToonException(
                            ErrorCode.NETWORK_TIMEOUT,
                            "Gemini network or timeout error on model '" + targetModel + "': " + e.getMessage(),
                            e
                    );
                }
                throw new KidsToonException(
                        defaultErrorCode,
                        "Gemini request failed on model '" + targetModel + "': " + e.getMessage(),
                        e
                );
            }
        }

        throw new KidsToonException(
                ErrorCode.NETWORK_TIMEOUT,
                "All configured Gemini models failed: " + (lastRetryableError != null ? lastRetryableError.getMessage() : "unknown error"),
                lastRetryableError
        );
    }

    private GeminiCallResponse parseGeminiResponse(String rawResponse, String requestedModel) {
        if (rawResponse == null || rawResponse.isBlank()) {
            throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, "Gemini returned an empty response body");
        }
        try {
            JsonNode root = objectMapper.readTree(rawResponse);

            JsonNode promptFeedback = root.path("promptFeedback");
            String blockReason = promptFeedback.path("blockReason").asText("");
            if (!blockReason.isBlank()) {
                throw new KidsToonException(
                        ErrorCode.PROMPT_SAFETY_VIOLATION,
                        "Gemini blocked prompt due to safety policy: " + blockReason
                );
            }

            JsonNode candidates = root.path("candidates");
            if (!candidates.isArray() || candidates.isEmpty()) {
                throw new KidsToonException(
                        ErrorCode.SCRIPT_VALIDATION_FAILED,
                        "Gemini response contained no candidates"
                );
            }

            JsonNode firstCandidate = candidates.get(0);
            String finishReason = firstCandidate.path("finishReason").asText("");
            if (SAFETY_FINISH_REASONS.contains(finishReason.toUpperCase(Locale.ROOT))) {
                throw new KidsToonException(
                        ErrorCode.PROMPT_SAFETY_VIOLATION,
                        "Gemini blocked output due to finishReason=" + finishReason
                );
            }
            if ("RECITATION".equalsIgnoreCase(finishReason)) {
                throw new KidsToonException(
                        ErrorCode.SCRIPT_VALIDATION_FAILED,
                        "Gemini stopped generation due to RECITATION policy"
                );
            }

            JsonNode parts = firstCandidate.path("content").path("parts");
            StringBuilder textBuilder = new StringBuilder();
            if (parts.isArray()) {
                for (JsonNode part : parts) {
                    if (part.path("thought").asBoolean(false)) {
                        continue;
                    }
                    if (part.hasNonNull("text")) {
                        textBuilder.append(part.path("text").asText(""));
                    }
                }
            }

            String combinedText = textBuilder.toString().trim();
            if (combinedText.isEmpty()) {
                throw new KidsToonException(
                        ErrorCode.SCRIPT_VALIDATION_FAILED,
                        "Gemini response had no text parts (finishReason=" + finishReason + ")"
                );
            }

            JsonNode usage = root.path("usageMetadata");
            int promptTokens = usage.path("promptTokenCount").asInt(0);
            int candidateTokens = usage.path("candidatesTokenCount").asInt(0);
            int totalTokens = usage.path("totalTokenCount").asInt(promptTokens + candidateTokens);
            String modelVersion = root.path("modelVersion").asText(requestedModel);

            return new GeminiCallResponse(combinedText, modelVersion, promptTokens, candidateTokens, totalTokens);
        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            throw new KidsToonException(
                    ErrorCode.SCRIPT_VALIDATION_FAILED,
                    "Failed to parse Gemini JSON response envelope: " + e.getMessage(),
                    e
            );
        }
    }

    private Map<String, Object> buildJsonGenerationBody(String systemInstruction, String userPrompt) {
        Map<String, Object> genConfig = new LinkedHashMap<>();
        genConfig.put("responseMimeType", "application/json");
        genConfig.put("temperature", Math.clamp(temperature, 0.0, 2.0));
        genConfig.put("maxOutputTokens", Math.max(256, maxOutputTokens));

        Map<String, Object> body = new LinkedHashMap<>();
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            body.put("system_instruction", Map.of("parts", List.of(Map.of("text", systemInstruction))));
        }
        body.put("contents", List.of(Map.of("parts", List.of(Map.of("text", userPrompt)))));
        body.put("generationConfig", genConfig);
        return body;
    }

    private Map<String, Object> buildTextGenerationBody(String systemInstruction, String userPrompt) {
        Map<String, Object> genConfig = new LinkedHashMap<>();
        genConfig.put("temperature", Math.clamp(temperature, 0.0, 2.0));
        genConfig.put("maxOutputTokens", Math.min(2048, Math.max(128, maxOutputTokens)));

        Map<String, Object> body = new LinkedHashMap<>();
        if (systemInstruction != null && !systemInstruction.isBlank()) {
            body.put("system_instruction", Map.of("parts", List.of(Map.of("text", systemInstruction))));
        }
        body.put("contents", List.of(Map.of("parts", List.of(Map.of("text", userPrompt)))));
        body.put("generationConfig", genConfig);
        return body;
    }

    private List<String> resolveCandidateModels() {
        LinkedHashSet<String> ordered = new LinkedHashSet<>();
        String primary = (model != null && !model.isBlank()) ? model.trim() : DEFAULT_MODEL;
        ordered.add(primary);
        if (fallbackModels != null && !fallbackModels.isBlank()) {
            for (String candidate : fallbackModels.split(",")) {
                if (candidate != null && !candidate.isBlank()) {
                    ordered.add(candidate.trim());
                }
            }
        }
        return new ArrayList<>(ordered);
    }

    private void requireConfiguredApiKey(ErrorCode errorCode) {
        if (apiKey == null || apiKey.isBlank() || apiKey.trim().startsWith("AIzaSyYour") || apiKey.trim().startsWith("replace-with")) {
            throw new KidsToonException(errorCode, "GEMINI_API_KEY is not configured with a valid API key");
        }
    }

    private String extractGoogleErrorMessage(String responseBody) {
        if (responseBody == null || responseBody.isBlank()) {
            return "empty error response";
        }
        try {
            JsonNode err = objectMapper.readTree(responseBody).path("error");
            String message = err.path("message").asText("");
            String status = err.path("status").asText("");
            if (!message.isBlank()) {
                return status.isBlank() ? message : status + ": " + message;
            }
        } catch (Exception ignored) {
        }
        return responseBody.length() > 300 ? responseBody.substring(0, 300) : responseBody;
    }

    private boolean isTimeoutOrNetworkError(Throwable error) {
        Throwable cur = error;
        while (cur != null) {
            if (cur instanceof WebClientRequestException
                    || cur instanceof TimeoutException
                    || cur instanceof io.netty.handler.timeout.TimeoutException
                    || cur instanceof io.netty.channel.ConnectTimeoutException
                    || cur instanceof java.io.IOException) {
                return true;
            }
            cur = cur.getCause();
        }
        return false;
    }

    private BigDecimal calculateCost(int promptTokens, int candidateTokens) {
        if (promptTokens <= 0 && candidateTokens <= 0) {
            return BigDecimal.ZERO;
        }
        BigDecimal million = BigDecimal.valueOf(1_000_000L);
        BigDecimal inputCost = BigDecimal.valueOf(promptTokens).multiply(INPUT_COST_PER_MILLION)
                .divide(million, 6, RoundingMode.HALF_UP);
        BigDecimal outputCost = BigDecimal.valueOf(candidateTokens).multiply(OUTPUT_COST_PER_MILLION)
                .divide(million, 6, RoundingMode.HALF_UP);
        return inputCost.add(outputCost).setScale(4, RoundingMode.HALF_UP);
    }

    private String extractScriptContentForSafety(String scriptJson) {
        try {
            JsonNode root = objectMapper.readTree(scriptJson);
            StringBuilder sb = new StringBuilder();
            sb.append(root.path("title").asText("")).append('\n');
            sb.append(root.path("logline").asText("")).append('\n');
            for (JsonNode c : root.path("characters")) {
                sb.append(c.path("name").asText("")).append(' ')
                        .append(c.path("visualDescriptionEn").asText("")).append(' ')
                        .append(c.path("personality").asText("")).append('\n');
            }
            JsonNode song = root.path("song");
            sb.append(song.path("lyrics").asText("")).append('\n');
            sb.append(song.path("musicStyleEn").asText("")).append('\n');
            for (JsonNode scene : root.path("scenes")) {
                for (JsonNode line : scene.path("lyricLines")) {
                    sb.append(line.asText("")).append(' ');
                }
                sb.append(scene.path("imagePromptEn").asText("")).append(' ')
                        .append(scene.path("motionPromptEn").asText("")).append('\n');
            }
            for (JsonNode yt : root.path("youtube").path("perLanguage")) {
                sb.append(yt.path("title").asText("")).append(' ')
                        .append(yt.path("description").asText("")).append('\n');
                for (JsonNode tag : yt.path("tags")) {
                    sb.append(tag.asText("")).append(' ');
                }
            }
            return sb.toString();
        } catch (Exception e) {
            return scriptJson;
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

    String buildSystemPrompt(ScriptPromptRequest request) {
        return """
                You are a world-class children's educational content creator, lyricist, and cartoon storyboard artist.
                Your task is to write a delightful, educational, and joyful musical cartoon script for preschool toddlers aged 2-6.

                MANDATORY RULES:
                1. Target audience: Preschool children (ages 2-6). Use very simple, warm vocabulary.
                2. Repetitive, catchy onomatopoeia is REQUIRED ("bip-bip", "vrum-vrum", "dini-dini", "la-la-la", "chug-chug").
                3. Total duration: %d seconds. Structure into 6 to 8 contiguous scenes covering the exact timeline from 0 to %d seconds.
                4. Song Lyrics: Must have tagged sections: [Intro], [Verse 1], [Chorus], [Verse 2], [Chorus], [Outro].
                5. Consistent Characters: Every scene's `imagePromptEn` MUST contain each present character's full `visualDescriptionEn` verbatim (min 30 chars), followed by the style suffix: "%s".
                6. CHILD SAFETY & COMPLIANCE:
                   - NO real people, NO copyrighted characters (e.g. Disney, Peppa, Cocomelon).
                   - NO violence, NO blood, NO weapons, NO scary faces or monsters.
                   - NO dangerous behavior shown as fun (e.g. crossing road alone, playing with sockets or fire).
                7. STABLE JSON SCHEMA: Return ONE JSON object with top-level keys:
                   - title (string <=100 chars), logline (string <=500 chars), targetAge ("2-6")
                   - characters: [{"name", "visualDescriptionEn" (>=20 chars), "personality"}]
                   - song: {"languageCode", "lyrics", "musicStyleEn", "bpm" (60..160), "key"}
                   - scenes: [{"index" (1..N), "startSec", "endSec", "lyricLines" ([string]), "imagePromptEn" (>=30 chars), "motionPromptEn" (>=10 chars), "characters" ([declared character names])}]
                   - youtube: {"perLanguage": [{"languageCode", "title", "description", "tags" ([string]), "hashtags" (max 5 items)}]}
                   - safety: {"containsBrandOrCharacterNames": false, "notes": string}
                8. OUTPUT LANGUAGE: Every viewer-facing text (title, logline, character `personality`, song lyrics, `lyricLines`,
                   YouTube title/description/tags/hashtags) MUST be written in the job's chosen language(s) given in the user
                   prompt, never in English unless English is requested. `song.languageCode` is the primary language code and
                   `youtube.perLanguage` MUST contain exactly one entry per requested language code (uz, ru or en).
                   Fields ending in `En` (visualDescriptionEn, imagePromptEn, motionPromptEn, musicStyleEn) stay in English.
                """.formatted(
                request.getDurationSec(),
                request.getDurationSec(),
                request.getStyleSuffix() != null ? request.getStyleSuffix() : "Pixar 3D cartoon style"
        );
    }

    static String languageName(String code) {
        String c = uz.kidstoon.common.i18n.AppLocale.resolve(code);
        return switch (c) {
            case "ru" -> "Russian (ru)";
            case "en" -> "English (en)";
            default -> "Uzbek, Latin script (uz)";
        };
    }

    String buildUserPrompt(ScriptPromptRequest request) {
        List<String> langs = (request.getLanguages() != null && !request.getLanguages().isEmpty())
                ? request.getLanguages()
                : List.of("uz");
        String languageList = langs.stream().map(GeminiLlmProvider::languageName)
                .distinct().collect(java.util.stream.Collectors.joining(", "));
        return """
                Create a full musical cartoon script on topic: "%s"
                Primary language(s): %s
                WRITE the title, logline, lyrics, lyricLines and all YouTube metadata (title, description, tags, hashtags) in: %s
                Music style: %s
                Total duration: %d seconds
                Negative prompt to respect: "%s"
                """.formatted(
                request.getTopic(),
                String.join(", ", langs),
                languageList,
                request.getMusicStyle() != null ? request.getMusicStyle() : "Joyful nursery rhyme",
                request.getDurationSec(),
                request.getNegativePrompt() != null ? request.getNegativePrompt() : ""
        );
    }

    private record GeminiCallResponse(
            String text,
            String modelUsed,
            int promptTokens,
            int candidateTokens,
            int totalTokens
    ) {
    }
}
