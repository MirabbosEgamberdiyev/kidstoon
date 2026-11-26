package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Primary;
import org.springframework.lang.Nullable;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.AiTextGenerationResult;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;

import java.math.BigDecimal;
import java.util.function.Supplier;

@Slf4j
@Service
@Primary
public class ResilientLlmProvider implements LlmProvider {

    private final LlmProvider primary;
    private final LlmProvider mockDelegate;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;
    private final String configuredType;

    public ResilientLlmProvider(
            LlmProvider primary,
            @Nullable LlmProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this(primary, mockDelegate, costTracker, circuitBreakerRegistry, "gemini");
    }

    @Autowired
    public ResilientLlmProvider(
            @Qualifier("geminiLlmProvider") LlmProvider primary,
            @Autowired(required = false) @Qualifier("mockLlmProvider") @Nullable LlmProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry,
            @Value("${kidstoon.providers.llm.type:gemini}") String configuredType
    ) {
        this.primary = primary;
        this.mockDelegate = mockDelegate;
        this.costTracker = costTracker;
        this.configuredType = configuredType;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("llmProvider")
                : CircuitBreaker.ofDefaults("llmProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_LLM[" + primary.getProviderName() + "]";
    }

    @Override
    public ScriptGenerationResult generateScript(ScriptPromptRequest request) {
        return ResilientProviderSupport.execute(
                "LLM",
                configuredType,
                mockDelegate != null,
                () -> primary.generateScript(request),
                primary.getProviderName(),
                mockDelegate != null ? () -> mockDelegate.generateScript(request) : null,
                mockDelegate != null ? mockDelegate.getProviderName() : "NONE",
                "GENERATE_SCRIPT",
                new BigDecimal("0.0100"),
                costTracker,
                circuitBreaker,
                r -> r != null ? r.getPromptTokens() : 0,
                r -> r != null ? r.getCandidateTokens() : 0,
                r -> 1,
                r -> r != null && r.getCostUsd() != null ? r.getCostUsd() : BigDecimal.ZERO
        );
    }

    @Override
    public VisionQcResult evaluateImageQuality(byte[] imageBytes, String expectedDescriptionEn) {
        if (ResilientProviderSupport.isMockMode(configuredType)) {
            if (mockDelegate == null) {
                throw new KidsToonException(ErrorCode.IMAGE_GENERATION_FAILED, "Mock QC disabled outside local/test profiles");
            }
            return mockDelegate.evaluateImageQuality(imageBytes, expectedDescriptionEn);
        }
        try {
            Supplier<VisionQcResult> decorated = CircuitBreaker.decorateSupplier(
                    circuitBreaker,
                    () -> primary.evaluateImageQuality(imageBytes, expectedDescriptionEn)
            );
            return decorated.get();
        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            throw new KidsToonException(
                    ErrorCode.IMAGE_GENERATION_FAILED,
                    "Image QC unavailable — failing closed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public ModerationResult moderateContent(String text) {
        try {
            return primary.moderateContent(text);
        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            throw new KidsToonException(
                    ErrorCode.PROMPT_SAFETY_VIOLATION,
                    "Content safety moderation unavailable — failing closed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public ModerationResult moderateContentWithAi(String text) {
        if (ResilientProviderSupport.isMockMode(configuredType)) {
            if (mockDelegate == null) {
                throw new KidsToonException(ErrorCode.PROMPT_SAFETY_VIOLATION, "Mock moderation disabled outside local/test profiles");
            }
            return mockDelegate.moderateContentWithAi(text);
        }
        try {
            Supplier<ModerationResult> decorated = CircuitBreaker.decorateSupplier(
                    circuitBreaker,
                    () -> primary.moderateContentWithAi(text)
            );
            return decorated.get();
        } catch (KidsToonException kex) {
            throw kex;
        } catch (Exception e) {
            throw new KidsToonException(
                    ErrorCode.PROMPT_SAFETY_VIOLATION,
                    "AI content safety moderation unavailable — failing closed: " + e.getMessage(),
                    e
            );
        }
    }

    @Override
    public AiTextGenerationResult generateText(String systemInstruction, String userPrompt) {
        return ResilientProviderSupport.execute(
                "LLM",
                configuredType,
                mockDelegate != null,
                () -> primary.generateText(systemInstruction, userPrompt),
                primary.getProviderName(),
                mockDelegate != null ? () -> mockDelegate.generateText(systemInstruction, userPrompt) : null,
                mockDelegate != null ? mockDelegate.getProviderName() : "NONE",
                "GENERATE_TEXT",
                new BigDecimal("0.0020"),
                costTracker,
                circuitBreaker,
                r -> r != null ? r.getPromptTokens() : 0,
                r -> r != null ? r.getCandidateTokens() : 0,
                r -> 1,
                r -> r != null && r.getCostUsd() != null ? r.getCostUsd() : BigDecimal.ZERO
        );
    }
}
