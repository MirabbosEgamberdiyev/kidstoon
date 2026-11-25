package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Service
@Primary
public class ResilientImageProvider implements ImageProvider {

    private final ImageProvider primary;
    private final ImageProvider fallback;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;

    public ResilientImageProvider(
            @Qualifier("imagenImageProvider") ImageProvider primary,
            @Qualifier("mockImageProvider") ImageProvider fallback,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this.primary = primary;
        this.fallback = fallback;
        this.costTracker = costTracker;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("imageProvider")
                : CircuitBreaker.ofDefaults("imageProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_IMAGE[" + primary.getProviderName() + "->" + fallback.getProviderName() + "]";
    }

    @Override
    public ImageGenerationResult generateImage(ImagePromptRequest request) {
        UUID tenantId = TenantContextHolder.getTenantId().orElse(null);
        long start = System.currentTimeMillis();

        try {
            Supplier<ImageGenerationResult> decorated = CircuitBreaker.decorateSupplier(circuitBreaker, () -> primary.generateImage(request));
            ImageGenerationResult result = decorated.get();
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "IMAGE",
                    primary.getProviderName(),
                    "GENERATE_IMAGE",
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
            log.warn("Primary image provider '{}' failed ({}). Failing over to '{}'",
                    primary.getProviderName(), e.getMessage(), fallback.getProviderName());

            ImageGenerationResult fallbackResult = fallback.generateImage(request);
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "IMAGE",
                    fallback.getProviderName(),
                    "GENERATE_IMAGE_FALLBACK",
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
