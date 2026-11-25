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
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.model.VideoGenerationResult;
import uz.kidstoon.providers.model.VideoPromptRequest;
import uz.kidstoon.providers.video.VideoProvider;

import java.math.BigDecimal;

@Slf4j
@Service
@Primary
public class ResilientVideoProvider implements VideoProvider {

    private final VideoProvider primary;
    private final VideoProvider mockDelegate;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;
    private final String configuredType;

    public ResilientVideoProvider(
            VideoProvider primary,
            @Nullable VideoProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this(primary, mockDelegate, costTracker, circuitBreakerRegistry, "kling");
    }

    @Autowired
    public ResilientVideoProvider(
            @Qualifier("klingVideoProvider") VideoProvider primary,
            @Autowired(required = false) @Qualifier("mockVideoProvider") @Nullable VideoProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry,
            @Value("${kidstoon.providers.video.type:kling}") String configuredType
    ) {
        this.primary = primary;
        this.mockDelegate = mockDelegate;
        this.costTracker = costTracker;
        this.configuredType = configuredType;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("videoProvider")
                : CircuitBreaker.ofDefaults("videoProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_VIDEO[" + primary.getProviderName() + "]";
    }

    @Override
    public VideoGenerationResult generateVideoClip(VideoPromptRequest request) {
        return ResilientProviderSupport.execute(
                "VIDEO",
                configuredType,
                mockDelegate != null,
                () -> primary.generateVideoClip(request),
                primary.getProviderName(),
                mockDelegate != null ? () -> mockDelegate.generateVideoClip(request) : null,
                mockDelegate != null ? mockDelegate.getProviderName() : "NONE",
                "GENERATE_VIDEO_CLIP",
                new BigDecimal("0.2500"),
                costTracker,
                circuitBreaker,
                r -> 0,
                r -> 0,
                r -> 1,
                r -> r != null && r.getCostUsd() != null ? r.getCostUsd() : BigDecimal.ZERO
        );
    }
}
