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
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;

import java.math.BigDecimal;

@Slf4j
@Service
@Primary
public class ResilientImageProvider implements ImageProvider {

    private final ImageProvider primary;
    private final ImageProvider mockDelegate;
    private final ProviderCostTracker costTracker;
    private final CircuitBreaker circuitBreaker;
    private final String configuredType;

    public ResilientImageProvider(
            ImageProvider primary,
            @Nullable ImageProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry
    ) {
        this(primary, mockDelegate, costTracker, circuitBreakerRegistry, "imagen");
    }

    @Autowired
    public ResilientImageProvider(
            @Qualifier("imagenImageProvider") ImageProvider primary,
            @Autowired(required = false) @Qualifier("mockImageProvider") @Nullable ImageProvider mockDelegate,
            ProviderCostTracker costTracker,
            CircuitBreakerRegistry circuitBreakerRegistry,
            @Value("${kidstoon.providers.image.type:imagen}") String configuredType
    ) {
        this.primary = primary;
        this.mockDelegate = mockDelegate;
        this.costTracker = costTracker;
        this.configuredType = configuredType;
        this.circuitBreaker = circuitBreakerRegistry != null
                ? circuitBreakerRegistry.circuitBreaker("imageProvider")
                : CircuitBreaker.ofDefaults("imageProvider");
    }

    @Override
    public String getProviderName() {
        return "RESILIENT_IMAGE[" + primary.getProviderName() + "]";
    }

    @Override
    public ImageGenerationResult generateImage(ImagePromptRequest request) {
        return ResilientProviderSupport.execute(
                "IMAGE",
                configuredType,
                mockDelegate != null,
                () -> primary.generateImage(request),
                primary.getProviderName(),
                mockDelegate != null ? () -> mockDelegate.generateImage(request) : null,
                mockDelegate != null ? mockDelegate.getProviderName() : "NONE",
                "GENERATE_IMAGE",
                new BigDecimal("0.0300"),
                costTracker,
                circuitBreaker,
                r -> 0,
                r -> 0,
                r -> 1,
                r -> r != null && r.getCostUsd() != null ? r.getCostUsd() : BigDecimal.ZERO
        );
    }
}
