package uz.kidstoon.api.security;

import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitingFilterTest {

    @Mock
    private RateLimiterService rateLimiterService;

    @Mock
    private FilterChain filterChain;

    @InjectMocks
    private RateLimitingFilter filter;

    private MockHttpServletRequest request;
    private MockHttpServletResponse response;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        response = new MockHttpServletResponse();
    }

    @Test
    @DisplayName("Allows request when tokens are available")
    void testRequestAllowed() throws ServletException, IOException {
        request.setRequestURI("/api/v1/cartoons");
        ConsumptionProbe probe = mock(ConsumptionProbe.class);
        when(probe.isConsumed()).thenReturn(true);
        when(probe.getRemainingTokens()).thenReturn(59L);
        when(rateLimiterService.probeUserLimit(anyString())).thenReturn(probe);

        filter.doFilterInternal(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("59");
        verify(filterChain).doFilter(request, response);
    }

    @Test
    @DisplayName("Rejects request with HTTP 429 when rate limit exceeded")
    void testRateLimitExceeded() throws ServletException, IOException {
        request.setRequestURI("/api/v1/auth/login");
        ConsumptionProbe probe = mock(ConsumptionProbe.class);
        when(probe.isConsumed()).thenReturn(false);
        when(probe.getNanosToWaitForRefill()).thenReturn(15_000_000_000L); // 15 seconds
        when(rateLimiterService.probeAuthLimit(anyString())).thenReturn(probe);

        filter.doFilterInternal(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("15");
        assertThat(response.getContentAsString()).contains("RATE_LIMIT_EXCEEDED");
        verify(filterChain, never()).doFilter(request, response);
    }

    @Test
    @DisplayName("Bypasses rate limiting for Swagger and Actuator endpoints")
    void testBypassDocsAndActuator() throws ServletException, IOException {
        request.setRequestURI("/actuator/health");

        filter.doFilterInternal(request, response, filterChain);

        assertThat(response.getStatus()).isEqualTo(200);
        verify(rateLimiterService, never()).probeUserLimit(anyString());
        verify(rateLimiterService, never()).probeAuthLimit(anyString());
        verify(filterChain).doFilter(request, response);
    }
}
