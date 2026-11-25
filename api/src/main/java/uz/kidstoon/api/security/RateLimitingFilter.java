package uz.kidstoon.api.security;

import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.io.IOException;
import java.net.InetAddress;
import java.util.UUID;

/**
 * Filter enforcing multi-class rate limiting using Bucket4j before endpoint execution.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitingFilter extends OncePerRequestFilter {

    private final RateLimiterService rateLimiterService;

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {

        String path = request.getRequestURI();

        // 1. Skip rate limiting for static / docs / metrics
        if (path.startsWith("/actuator") || path.startsWith("/swagger-ui") || path.startsWith("/v3/api-docs")) {
            filterChain.doFilter(request, response);
            return;
        }

        String clientIp = resolveClientIp(request);
        ConsumptionProbe probe;

        // 2. Auth, MFA, Enrollment & Refresh Endpoints: Strict rate limit per IP address
        if (isAuthEndpoint(path)) {
            probe = rateLimiterService.probeAuthLimit(clientIp);
            if (!probe.isConsumed()) {
                handleRateLimitExceeded(response, probe, "Too many authentication attempts. Please wait.");
                return;
            }
        }
        // 3. Job Creation: Rate limit per Tenant
        else if (path.equals("/api/v1/jobs") && "POST".equalsIgnoreCase(request.getMethod())) {
            String tenantKey = TenantContextHolder.getContext()
                    .map(TenantContext::getTenantId)
                    .map(UUID::toString)
                    .orElse(clientIp);

            probe = rateLimiterService.probeTenantJobLimit(tenantKey);
            if (!probe.isConsumed()) {
                handleRateLimitExceeded(response, probe, "Tenant job submission quota burst limit reached. Please wait.");
                return;
            }
        }
        // 4. Standard API: Rate limit per User or IP
        else if (path.startsWith("/api/")) {
            String userKey = TenantContextHolder.getContext()
                    .map(TenantContext::getUserId)
                    .map(UUID::toString)
                    .orElse(clientIp);

            probe = rateLimiterService.probeUserLimit(userKey);
            if (!probe.isConsumed()) {
                handleRateLimitExceeded(response, probe, "API rate limit exceeded. Please back off.");
                return;
            }
        } else {
            probe = null;
        }

        if (probe != null && probe.isConsumed()) {
            response.setHeader("X-RateLimit-Remaining", String.valueOf(probe.getRemainingTokens()));
        }

        filterChain.doFilter(request, response);
    }

    private void handleRateLimitExceeded(HttpServletResponse response, ConsumptionProbe probe, String message) throws IOException {
        long waitForRefillSeconds = Math.max(1, probe.getNanosToWaitForRefill() / 1_000_000_000);

        response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setHeader("Retry-After", String.valueOf(waitForRefillSeconds));
        response.setHeader("X-RateLimit-Remaining", "0");

        String jsonError = String.format(
                "{\"code\":\"RATE_LIMIT_EXCEEDED\",\"message\":\"%s\",\"retryAfterSeconds\":%d}",
                message, waitForRefillSeconds
        );
        response.getWriter().write(jsonError);
    }

    private boolean isAuthEndpoint(String path) {
        return path.contains("/auth/login")
                || path.contains("/auth/signup")
                || path.contains("/auth/register")
                || path.contains("/auth/mfa")
                || path.contains("/auth/enroll")
                || path.contains("/auth/refresh")
                || path.contains("/auth/forgot-password");
    }

    private String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (isTrustedInternalProxy(remoteAddr)) {
            String xForwardedFor = request.getHeader("X-Forwarded-For");
            if (xForwardedFor != null && !xForwardedFor.isBlank()) {
                String[] hops = xForwardedFor.split(",");
                for (int i = hops.length - 1; i >= 0; i--) {
                    String candidate = hops[i].trim();
                    if (!candidate.isEmpty() && !isTrustedInternalProxy(candidate)) {
                        return candidate;
                    }
                }
                return hops[0].trim();
            }
            String xRealIp = request.getHeader("X-Real-IP");
            if (xRealIp != null && !xRealIp.isBlank()) {
                return xRealIp.trim();
            }
        }
        return remoteAddr;
    }

    private boolean isTrustedInternalProxy(String ip) {
        if (ip == null || ip.isBlank()) {
            return false;
        }
        try {
            InetAddress addr = InetAddress.getByName(ip.trim());
            return addr.isLoopbackAddress() || addr.isSiteLocalAddress() || addr.isLinkLocalAddress();
        } catch (Exception e) {
            return false;
        }
    }
}
