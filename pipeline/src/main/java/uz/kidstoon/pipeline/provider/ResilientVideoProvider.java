package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;
import uz.kidstoon.providers.video.VideoProvider;

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Service
@Primary
public class ResilientVideoProvider implements VideoProvider {

    private final VideoProvider primary;
    private final VideoProvider fallback;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;

    public ResilientVideoProvider(
            @Qualifier("klingVideoProvider") VideoProvider primary,
            @Qualifier("mockVideoProvider") VideoProvider fallback,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this.primary = primary;
        this.fallback = fallback;
        this.costTracker = costTracker;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("videoProvider")
                : CircuitBreaker.ofDefaults("videoProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_VIDEO[" + primary.getProviderName() + "->" + fallback.getProviderName() + "]";
    }

    @Override
    public VideoGenerationResult generateVideoClip(VideoPromptRequest request) {
        UUID tenantId = TenantContextHolder.getTenantId().orElse(null);
        long start = System.currentTimeMillis();

        try {
            Supplier<VideoGenerationResult> decorated = CircuitBreaker.decorateSupplier(circuitBreaker, () -> primary.generateVideoClip(request));
            VideoGenerationResult result = decorated.get();
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "VIDEO",
                    primary.getProviderName(),
                    "GENERATE_VIDEO_CLIP",
                    0,
                    0,
                    1,
                    duration,
                    result.getCostUsd(),
                    "SUCCESS",
                    null
            );
            return result;

        } catch (Exception e) {
            log.warn("Primary video provider '{}' failed ({}). Failing over to '{}'",
                    primary.getProviderName(), e.getMessage(), fallback.getProviderName());

            VideoGenerationResult fallbackResult = fallback.generateVideoClip(request);
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "VIDEO",
                    fallback.getProviderName(),
                    "GENERATE_VIDEO_CLIP_FALLBACK",
                    0,
                    0,
                    1,
                    duration,
                    fallbackResult.getCostUsd(),
                    "FALLBACK",
                    e.getMessage()
            );
            return fallbackResult;
        }
    }
}
