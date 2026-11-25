package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreaker;
import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.model.MusicGenerationResult;
import uz.kidstoon.providers.model.MusicPromptRequest;
import uz.kidstoon.providers.music.MusicProvider;

import java.util.UUID;
import java.util.function.Supplier;

@Slf4j
@Service
@Primary
public class ResilientMusicProvider implements MusicProvider {

    private final MusicProvider primary;
    private final MusicProvider fallback;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;

    public ResilientMusicProvider(
            @Qualifier("elevenLabsMusicProvider") MusicProvider primary,
            @Qualifier("mockMusicProvider") MusicProvider fallback,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this.primary = primary;
        this.fallback = fallback;
        this.costTracker = costTracker;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("musicProvider")
                : CircuitBreaker.ofDefaults("musicProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_MUSIC[" + primary.getProviderName() + "->" + fallback.getProviderName() + "]";
    }

    @Override
    public MusicGenerationResult generateMusic(MusicPromptRequest request) {
        UUID tenantId = TenantContextHolder.getTenantId().orElse(null);
        long start = System.currentTimeMillis();

        try {
            Supplier<MusicGenerationResult> decorated = CircuitBreaker.decorateSupplier(circuitBreaker, () -> primary.generateMusic(request));
            MusicGenerationResult result = decorated.get();
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "MUSIC",
                    primary.getProviderName(),
                    "GENERATE_MUSIC",
                    0,
                    0,
                    request.getTargetDurationSec(),
                    duration,
                    result.getCostUsd(),
                    "SUCCESS",
                    null
            );
            return result;

        } catch (Exception e) {
            log.warn("Primary music provider '{}' failed ({}). Failing over to '{}'",
                    primary.getProviderName(), e.getMessage(), fallback.getProviderName());

            MusicGenerationResult fallbackResult = fallback.generateMusic(request);
            long duration = System.currentTimeMillis() - start;

            costTracker.recordCall(
                    tenantId,
                    null,
                    "MUSIC",
                    fallback.getProviderName(),
                    "GENERATE_MUSIC_FALLBACK",
                    0,
                    0,
                    request.getTargetDurationSec(),
                    duration,
                    fallbackResult.getCostUsd(),
                    "FALLBACK",
                    e.getMessage()
            );
            return fallbackResult;
        }
    }
}
