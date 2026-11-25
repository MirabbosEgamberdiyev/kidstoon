package uz.kidstoon.pipeline.provider;

import io.github.resilience4j.circuitbreaker.CircuitBreakerRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.provider.ProviderCostTracker;
import uz.kidstoon.providers.image.ImageProvider;
import uz.kidstoon.providers.llm.LlmProvider;
import uz.kidstoon.providers.model.ImageGenerationResult;
import uz.kidstoon.providers.model.ImagePromptRequest;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class ResilientProviderTest {

    @Mock private ImageProvider primary;
    @Mock private ImageProvider fallback;
    @Mock private LlmProvider primaryLlm;
    @Mock private LlmProvider fallbackLlm;
    @Mock private ProviderCostTracker costTracker;

    private ResilientImageProvider resilientProvider;
    private UUID tenantId;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        TenantContextHolder.setContext(TenantContext.of(tenantId, UUID.randomUUID(), TenantRole.OWNER));
        when(primary.getProviderName()).thenReturn("GOOGLE_IMAGEN_3");
        when(fallback.getProviderName()).thenReturn("MOCK_IMAGE");
        when(primaryLlm.getProviderName()).thenReturn("GOOGLE_GEMINI");
        when(fallbackLlm.getProviderName()).thenReturn("MOCK_LLM");

        resilientProvider = new ResilientImageProvider(
                primary,
                fallback,
                costTracker,
                CircuitBreakerRegistry.ofDefaults()
        );
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Should return primary result and log SUCCESS with tenantId when primary provider succeeds")
    void testPrimarySuccess() {
        ImagePromptRequest request = ImagePromptRequest.builder().promptEn("Cute rabbit").build();
        ImageGenerationResult expectedResult = ImageGenerationResult.builder()
                .imageBytes(new byte[]{1, 2, 3})
                .costUsd(new BigDecimal("0.0300"))
                .build();

        when(primary.generateImage(request)).thenReturn(expectedResult);

        ImageGenerationResult result = resilientProvider.generateImage(request);

        assertThat(result).isSameAs(expectedResult);
        verify(costTracker).validateBudget(eq(tenantId), any());
        verify(primary).generateImage(request);
        verify(fallback, never()).generateImage(any());
        verify(costTracker).recordCall(
                eq(tenantId), isNull(), eq("IMAGE"), eq("GOOGLE_IMAGEN_3"), eq("GENERATE_IMAGE"),
                eq(0), eq(0), eq(1), anyLong(), eq(new BigDecimal("0.0300")), eq("SUCCESS"), isNull()
        );
    }

    @Test
    @DisplayName("P0-10: Should NOT silently fall back to mock when primary provider fails; records FAILED and rethrows")
    void shouldFailAndNeverFallbackToMockOnPrimaryException() {
        ImagePromptRequest request = ImagePromptRequest.builder().promptEn("Cute rabbit").build();

        when(primary.generateImage(request)).thenThrow(new RuntimeException("Imagen 3 API Quota Exceeded (429)"));

        assertThatThrownBy(() -> resilientProvider.generateImage(request))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("429");

        verify(fallback, never()).generateImage(any());
        verify(costTracker).recordCall(
                eq(tenantId), isNull(), eq("IMAGE"), eq("GOOGLE_IMAGEN_3"), eq("GENERATE_IMAGE"),
                eq(0), eq(0), eq(1), anyLong(), eq(BigDecimal.ZERO), eq("FAILED"), contains("Quota Exceeded")
        );
    }

    @Test
    @DisplayName("P0-10: Vision QC and content moderation must fail closed when primary LLM fails")
    void shouldFailClosedForQcAndModeration() {
        ResilientLlmProvider resilientLlm = new ResilientLlmProvider(
                primaryLlm, fallbackLlm, costTracker, CircuitBreakerRegistry.ofDefaults(), "gemini"
        );
        when(primaryLlm.evaluateImageQuality(any(), any())).thenThrow(new RuntimeException("Vision timeout"));
        when(primaryLlm.moderateContent(any())).thenThrow(new RuntimeException("Safety service unavailable"));

        assertThatThrownBy(() -> resilientLlm.evaluateImageQuality(new byte[]{1}, "bunny"))
                .isInstanceOf(KidsToonException.class);
        assertThatThrownBy(() -> resilientLlm.moderateContent("bunny"))
                .isInstanceOf(KidsToonException.class);
        verify(fallbackLlm, never()).evaluateImageQuality(any(), any());
        verify(fallbackLlm, never()).moderateContent(any());
    }
}
