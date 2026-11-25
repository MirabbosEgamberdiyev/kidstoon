package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResilientProviderTest {

    @Mock
    private ImageProvider primary;

    @Mock
    private ImageProvider fallback;

    @Mock
    private ProviderCostTracker costTracker;

    private ResilientImageProvider resilientProvider;

    @BeforeEach
    void setUp() {
        when(primary.getProviderName()).thenReturn("GOOGLE_IMAGEN_3");
        when(fallback.getProviderName()).thenReturn("MOCK_IMAGE");

        resilientProvider = new ResilientImageProvider(
                primary,
                fallback,
                costTracker,
                CircuitBreakerRegistry.ofDefaults()
        );
    }

    @Test
    @DisplayName("Should return primary result and log SUCCESS when primary provider succeeds")
    void testPrimarySuccess() {
        ImagePromptRequest request = ImagePromptRequest.builder().promptEn("Cute rabbit").build();
        ImageGenerationResult expectedResult = ImageGenerationResult.builder()
                .imageBytes(new byte[]{1, 2, 3})
                .costUsd(new BigDecimal("0.0300"))
                .build();

        when(primary.generateImage(request)).thenReturn(expectedResult);

        ImageGenerationResult result = resilientProvider.generateImage(request);

        assertThat(result).isSameAs(expectedResult);
        verify(primary).generateImage(request);
        verify(fallback, never()).generateImage(any());
        verify(costTracker).recordCall(
                isNull(), isNull(), eq("IMAGE"), eq("GOOGLE_IMAGEN_3"), eq("GENERATE_IMAGE"),
                eq(0), eq(0), eq(1), anyLong(), eq(new BigDecimal("0.0300")), eq("SUCCESS"), isNull()
        );
    }

    @Test
    @DisplayName("Should automatically failover to fallback and log FALLBACK when primary provider fails")
    void testFailoverOnPrimaryException() {
        ImagePromptRequest request = ImagePromptRequest.builder().promptEn("Cute rabbit").build();
        ImageGenerationResult fallbackResult = ImageGenerationResult.builder()
                .imageBytes(new byte[]{4, 5, 6})
                .costUsd(BigDecimal.ZERO)
                .build();

        when(primary.generateImage(request)).thenThrow(new RuntimeException("Imagen 3 API Quota Exceeded (429)"));
        when(fallback.generateImage(request)).thenReturn(fallbackResult);

        ImageGenerationResult result = resilientProvider.generateImage(request);

        assertThat(result).isSameAs(fallbackResult);
        verify(primary).generateImage(request);
        verify(fallback).generateImage(request);
        verify(costTracker).recordCall(
                isNull(), isNull(), eq("IMAGE"), eq("MOCK_IMAGE"), eq("GENERATE_IMAGE_FALLBACK"),
                eq(0), eq(0), eq(1), anyLong(), eq(BigDecimal.ZERO), eq("FALLBACK"), contains("Quota Exceeded")
        );
    }
}
