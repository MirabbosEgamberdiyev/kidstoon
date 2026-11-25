package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.ModerationResult;
import uz.kidstoon.providers.model.ScriptGenerationResult;
import uz.kidstoon.providers.model.ScriptPromptRequest;
import uz.kidstoon.providers.model.VisionQcResult;

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Service
@Primary
public class ResilientLlmProvider implements LlmProvider {

    private final LlmProvider primary;
    private final LlmProvider fallback;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;

    public ResilientLlmProvider(
            @Qualifier("geminiLlmProvider") LlmProvider primary,
            @Qualifier("mockLlmProvider") LlmProvider fallback,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this.primary = primary;
        this.fallback = fallback;
        this.costTracker = costTracker;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("llmProvider")
                : CircuitBreaker.ofDefaults("llmProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_LLM[" + primary.getProviderName() + "->" + fallback.getProviderName() + "]";
    }

    @Override
    public ScriptGenerationResult generateScript(ScriptPromptRequest request) {
        UUID tenantId = TenantContextHolder.getTenantId().orElse(null);
        long start = System.currentTimeMillis();

        try {
            Supplier<ScriptGenerationResult> decorated = CircuitBreaker.decorateSupplier(circuitBreaker, () -> primary.generateScript(request));
            ScriptGenerationResult result = decorated.get();
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "LLM",
                    primary.getProviderName(),
                    "GENERATE_SCRIPT",
                    result.getPromptTokens(),
                    result.getCandidateTokens(),
                    1,
                    duration,
                    result.getCostUsd(),
                    "SUCCESS",
                    null
            );
            return result;

        } catch (Exception e) {
            log.warn("Primary LLM provider '{}' failed ({}). Failing over to '{}'",
                    primary.getProviderName(), e.getMessage(), fallback.getProviderName());

            ScriptGenerationResult fallbackResult = fallback.generateScript(request);
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "LLM",
                    fallback.getProviderName(),
                    "GENERATE_SCRIPT_FALLBACK",
                    fallbackResult.getPromptTokens(),
                    fallbackResult.getCandidateTokens(),
                    1,
                    duration,
                    fallbackResult.getCostUsd(),
                    "FALLBACK",
                    e.getMessage()
            );
            return fallbackResult;
        }
    }

    @Override
    public VisionQcResult evaluateImageQuality(byte[] imageBytes, String expectedDescriptionEn) {
        try {
            return primary.evaluateImageQuality(imageBytes, expectedDescriptionEn);
        } catch (Exception e) {
            log.warn("Primary Vision QC failed, using fallback QC: {}", e.getMessage());
            return fallback.evaluateImageQuality(imageBytes, expectedDescriptionEn);
        }
    }

    @Override
    public ModerationResult moderateContent(String text) {
        try {
            return primary.moderateContent(text);
        } catch (Exception e) {
            log.warn("Primary Moderation failed, using fallback Moderation: {}", e.getMessage());
            return fallback.moderateContent(text);
        }
    }
}
