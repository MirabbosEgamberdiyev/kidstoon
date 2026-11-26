package uz.kidstoon.api.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.security.AuthExpressions;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;

import java.math.BigDecimal;
import java.util.Base64;
import java.util.List;

@Tag(name = "AI Studio", description = "Live Gemini AI text, script, child-safety moderation, and vision QC operations")
@RestController
@RequestMapping("/api/v1/ai")
@Profile("!render")
@RequiredArgsConstructor
public class AiController {

    private final LlmProvider llmProvider;
    private final ObjectMapper objectMapper;

    @Value("${kidstoon.providers.llm.type:gemini}")
    private String providerType;

    @Value("${kidstoon.providers.llm.model:gemini-flash-latest}")
    private String primaryModel;

    @Value("${kidstoon.providers.llm.fallback-models:}")
    private String fallbackModels;

    @Value("${kidstoon.providers.llm.api-key:}")
    private String apiKey;

    @Operation(summary = "Inspect active AI provider configuration and optionally probe live Gemini connectivity")
    @GetMapping("/status")
    @PreAuthorize(AuthExpressions.TENANT_READ)
    public ResponseEntity<AiStatusResponse> getStatus(@RequestParam(defaultValue = "false") boolean probe) {
        boolean configured = apiKey != null && !apiKey.isBlank()
                && !apiKey.trim().startsWith("AIzaSyYour")
                && !apiKey.trim().startsWith("replace-with");

        Boolean probeOk = null;
        String probeModel = null;
        String probeMessage = null;
        if (probe) {
            AiTextGenerationResult ping = llmProvider.generateText(
                    "Respond concisely with OK.",
                    "Health check: say OK."
            );
            probeOk = ping.getText() != null && !ping.getText().isBlank();
            probeModel = ping.getModelUsed();
            probeMessage = ping.getText();
        }

        return ResponseEntity.ok(AiStatusResponse.builder()
                .provider(llmProvider.getProviderName())
                .providerType(providerType)
                .primaryModel(primaryModel)
                .fallbackModels(fallbackModels)
                .apiKeyConfigured(configured)
                .liveProbePassed(probeOk)
                .probeModelUsed(probeModel)
                .probeResponse(probeMessage)
                .build());
    }

    @Operation(summary = "Generate text via configured Gemini AI model with child-safety checks and cost tracking")
    @PostMapping("/generate-text")
    @PreAuthorize(AuthExpressions.TENANT_WRITE)
    public ResponseEntity<AiTextGenerationResult> generateText(@Valid @RequestBody GenerateTextRequest request) {
        return ResponseEntity.ok(llmProvider.generateText(request.getSystemInstruction(), request.getPrompt()));
    }

    @Operation(summary = "Generate and schema-validate a full musical cartoon script preview via Gemini")
    @PostMapping("/script-preview")
    @PreAuthorize(AuthExpressions.TENANT_WRITE)
    public ResponseEntity<ScriptPreviewResponse> generateScriptPreview(@Valid @RequestBody ScriptPreviewRequest request) {
        ScriptPromptRequest promptRequest = ScriptPromptRequest.builder()
                .topic(request.getTopic())
                .languages(request.getLanguages() != null && !request.getLanguages().isEmpty()
                        ? request.getLanguages()
                        : List.of("uz"))
                .durationSec(request.getDurationSec() > 0 ? request.getDurationSec() : 60)
                .styleName(request.getStyleName() != null ? request.getStyleName() : "Pixar 3D Cartoon")
                .styleSuffix(request.getStyleSuffix() != null ? request.getStyleSuffix() : "friendly Pixar 3D cartoon style")
                .negativePrompt(request.getNegativePrompt() != null ? request.getNegativePrompt() : "")
                .musicStyle(request.getMusicStyle() != null ? request.getMusicStyle() : "Joyful preschool nursery rhyme")
                .build();

        ScriptGenerationResult result = llmProvider.generateScript(promptRequest);
        JsonNode parsedScript;
        try {
            parsedScript = objectMapper.readTree(result.getJsonPayload());
        } catch (Exception e) {
            throw new KidsToonException(ErrorCode.SCRIPT_VALIDATION_FAILED, "Generated script is not valid JSON", e);
        }

        return ResponseEntity.ok(ScriptPreviewResponse.builder()
                .script(parsedScript)
                .validated(result.isValidated())
                .schemaVersion(result.getSchemaVersion())
                .promptTokens(result.getPromptTokens())
                .candidateTokens(result.getCandidateTokens())
                .costUsd(result.getCostUsd())
                .build());
    }

    @Operation(summary = "Run child-safety moderation (rule-based + optional Gemini AI deep check)")
    @PostMapping("/moderate")
    @PreAuthorize(AuthExpressions.TENANT_READ)
    public ResponseEntity<ModerationResult> moderateContent(@Valid @RequestBody ModerateContentRequest request) {
        ModerationResult result = request.isUseAi()
                ? llmProvider.moderateContentWithAi(request.getText())
                : llmProvider.moderateContent(request.getText());
        return ResponseEntity.ok(result);
    }

    @Operation(summary = "Run multimodal Gemini Vision QC on a Base64-encoded PNG image")
    @PostMapping("/vision-qc")
    @PreAuthorize(AuthExpressions.TENANT_WRITE)
    public ResponseEntity<VisionQcResult> evaluateVisionQc(@Valid @RequestBody VisionQcRequest request) {
        byte[] imageBytes;
        try {
            imageBytes = Base64.getDecoder().decode(request.getImageBase64().trim());
        } catch (IllegalArgumentException e) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "imageBase64 is not valid Base64", e);
        }
        if (imageBytes.length == 0) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Decoded image payload is empty");
        }
        return ResponseEntity.ok(llmProvider.evaluateImageQuality(imageBytes, request.getExpectedDescriptionEn()));
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class AiStatusResponse {
        private String provider;
        private String providerType;
        private String primaryModel;
        private String fallbackModels;
        private boolean apiKeyConfigured;
        private Boolean liveProbePassed;
        private String probeModelUsed;
        private String probeResponse;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GenerateTextRequest {
        @NotBlank(message = "Prompt is required")
        @Size(max = 8000, message = "Prompt length cannot exceed 8000 characters")
        private String prompt;

        @Size(max = 4000, message = "System instruction cannot exceed 4000 characters")
        private String systemInstruction;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScriptPreviewRequest {
        @NotBlank(message = "Topic is required")
        @Size(max = 500, message = "Topic length cannot exceed 500 characters")
        private String topic;
        private List<String> languages;
        @Min(20)
        @Max(180)
        private int durationSec = 60;
        private String styleName;
        private String styleSuffix;
        private String negativePrompt;
        private String musicStyle;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ModerateContentRequest {
        @NotBlank(message = "Text is required")
        @Size(max = 8000, message = "Text length cannot exceed 8000 characters")
        private String text;
        private boolean useAi = false;
    }

    @Data
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VisionQcRequest {
        @NotBlank(message = "imageBase64 is required")
        private String imageBase64;
        @NotBlank(message = "expectedDescriptionEn is required")
        @Size(max = 2000)
        private String expectedDescriptionEn;
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class ScriptPreviewResponse {
        private JsonNode script;
        private boolean validated;
        private String schemaVersion;
        private int promptTokens;
        private int candidateTokens;
        private BigDecimal costUsd;
    }
}
