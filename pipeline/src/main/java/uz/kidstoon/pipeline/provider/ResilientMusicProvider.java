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
import uz.kidstoon.providers.model.MusicGenerationResult;
import uz.kidstoon.providers.model.MusicPromptRequest;
import uz.kidstoon.providers.music.MusicProvider;

import java.math.BigDecimal;

@Slf4j
@Service
@Primary
public class ResilientMusicProvider implements MusicProvider {

    private final MusicProvider primary;
    private final MusicProvider mockDelegate;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;
    private final String configuredType;

    public ResilientMusicProvider(
            MusicProvider primary,
            @Nullable MusicProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this(primary, mockDelegate, costTracker, circuitBreakerRegistry, "elevenlabs");
    }

    @Autowired
    public ResilientMusicProvider(
            @Qualifier("elevenLabsMusicProvider") MusicProvider primary,
            @Autowired(required = false) @Qualifier("mockMusicProvider") @Nullable MusicProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry,
            @Value("${kidstoon.providers.music.type:elevenlabs}") String configuredType
    ) {
        this.primary = primary;
        this.mockDelegate = mockDelegate;
        this.costTracker = costTracker;
        this.configuredType = configuredType;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("musicProvider")
                : CircuitBreaker.ofDefaults("musicProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_MUSIC[" + primary.getProviderName() + "]";
    }

    @Override
    public MusicGenerationResult generateMusic(MusicPromptRequest request) {
        return ResilientProviderSupport.execute(
                "MUSIC",
                configuredType,
                mockDelegate != null,
                () -> primary.generateMusic(request),
                primary.getProviderName(),
                mockDelegate != null ? () -> mockDelegate.generateMusic(request) : null,
                mockDelegate != null ? mockDelegate.getProviderName() : "NONE",
                "GENERATE_MUSIC",
                new BigDecimal("0.1000"),
                costTracker,
                circuitBreaker,
                r -> 0,
                r -> 0,
                r -> request.getTargetDurationSec(),
                r -> r != null && r.getCostUsd() != null ? r.getCostUsd() : BigDecimal.ZERO
        );
    }
}
