package uz.kidstoon.api.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateWebhookRequest;
import uz.kidstoon.api.webhook.WebhookService;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.security.SsrfValidator;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.WebhookDeliveryAttemptRepository;
import uz.kidstoon.domain.repository.WebhookSubscriptionRepository;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ExternalSecurityAndSsrfTest {

    @Test
    @DisplayName("RateLimitingFilter ignores raw spoofed X-Forwarded-For headers and limits by remoteAddr")
    void shouldIgnoreSpoofedXForwardedForHeader() throws Exception {
        RateLimiterService rateLimiterService = mock(RateLimiterService.class);
        ConsumptionProbe okProbe = mock(ConsumptionProbe.class);
        when(okProbe.isConsumed()).thenReturn(true);
        when(okProbe.getRemainingTokens()).thenReturn(9L);
        when(rateLimiterService.probeAuthLimit("198.51.100.10")).thenReturn(okProbe);

        RateLimitingFilter filter = new RateLimitingFilter(rateLimiterService);
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        request.setRemoteAddr("198.51.100.10");
        request.addHeader("X-Forwarded-For", "203.0.113.99");

        filter.doFilterInternal(request, new MockHttpServletResponse(), mock(FilterChain.class));

        verify(rateLimiterService).probeAuthLimit("198.51.100.10");
        verify(rateLimiterService, never()).probeAuthLimit("203.0.113.99");
    }

    @Test
    @DisplayName("WebhookService blocks SSRF cloud metadata and loopback URLs on creation")
    void shouldBlockSsrfUrlWhenCreatingWebhookSubscription() {
        WebhookSubscriptionRepository subRepo = mock(WebhookSubscriptionRepository.class);
        WebhookDeliveryAttemptRepository delRepo = mock(WebhookDeliveryAttemptRepository.class);
        TenantRepository tenantRepo = mock(TenantRepository.class);

        UUID tenantId = UUID.randomUUID();
        Tenant tenant = Tenant.builder().name("Test Studio").build();
        tenant.setId(tenantId);
        when(tenantRepo.findById(tenantId)).thenReturn(Optional.of(tenant));

        WebhookService webhookService = new WebhookService(
                subRepo, delRepo, tenantRepo, new ObjectMapper(), new SsrfValidator(), WebClient.builder()
        );

        assertThatThrownBy(() -> webhookService.createSubscription(
                tenantId, new CreateWebhookRequest("http://169.254.169.254/latest/meta-data", "job.completed")))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));

        assertThatThrownBy(() -> webhookService.createSubscription(
                tenantId, new CreateWebhookRequest("http://127.0.0.1:8080/actuator/prometheus", "job.completed")))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(((KidsToonException) ex).getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED));
    }
}
