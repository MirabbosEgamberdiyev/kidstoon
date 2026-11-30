package uz.kidstoon.api.security;

import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.io.IOException;
import java.net.InetAddress;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Filter enforcing multi-class rate limiting using Bucket4j before endpoint execution.
 */
@Slf4j
@Component
public class RateLimitingFilter extends OncePerRequestFilter {

    /** Loopback, RFC1918, link-local and IPv6 unique-local ranges (the previous hard-coded behaviour). */
    static final String DEFAULT_TRUSTED_PROXY_CIDRS =
            "127.0.0.0/8,::1/128,10.0.0.0/8,172.16.0.0/12,192.168.0.0/16,169.254.0.0/16,fe80::/10,fc00::/7";

    private static final Pattern IPV4_LITERAL = Pattern.compile("^\\d{1,3}(\\.\\d{1,3}){3}$");
    private static final Pattern IPV6_CHARS = Pattern.compile("^[0-9a-fA-F:.]+$");

    private final RateLimiterService rateLimiterService;
    private final List<Cidr> trustedProxies;

    public RateLimitingFilter(RateLimiterService rateLimiterService) {
        this(rateLimiterService, DEFAULT_TRUSTED_PROXY_CIDRS);
    }

    @Autowired
    public RateLimitingFilter(
            RateLimiterService rateLimiterService,
            @Value("${kidstoon.security.trusted-proxy-cidrs:" + DEFAULT_TRUSTED_PROXY_CIDRS + "}") String trustedProxyCidrs
    ) {
        this.rateLimiterService = rateLimiterService;
        this.trustedProxies = parseCidrs(
                trustedProxyCidrs == null || trustedProxyCidrs.isBlank() ? DEFAULT_TRUSTED_PROXY_CIDRS : trustedProxyCidrs);
    }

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
                || path.contains("/auth/forgot-password")
                || path.contains("/auth/reset-password")
                || path.contains("/auth/verify-email");
    }

    /**
     * Resolves the client IP used as the rate-limit key.
     *
     * <ul>
     *   <li>If the direct peer is NOT within {@code kidstoon.security.trusted-proxy-cidrs}, forwarding
     *       headers are ignored entirely and the peer address is used.</li>
     *   <li>Otherwise X-Forwarded-For is walked from the right, skipping only hops inside the trusted
     *       CIDRs; the first untrusted hop is the client.</li>
     *   <li>If every hop is trusted, or the first untrusted hop is not a valid IP literal, the direct peer
     *       address is returned (never a client-controlled left-most value).</li>
     * </ul>
     */
    String resolveClientIp(HttpServletRequest request) {
        String remoteAddr = request.getRemoteAddr();
        if (!isTrustedProxy(remoteAddr)) {
            return remoteAddr;
        }
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isBlank()) {
            String[] hops = xForwardedFor.split(",");
            for (int i = hops.length - 1; i >= 0; i--) {
                String candidate = hops[i].trim();
                if (candidate.isEmpty()) {
                    continue;
                }
                if (parseIpLiteral(candidate) == null) {
                    return remoteAddr;
                }
                if (!isTrustedProxy(candidate)) {
                    return candidate;
                }
            }
            return remoteAddr;
        }
        String xRealIp = request.getHeader("X-Real-IP");
        if (xRealIp != null && !xRealIp.isBlank() && parseIpLiteral(xRealIp.trim()) != null) {
            return xRealIp.trim();
        }
        return remoteAddr;
    }

    private boolean isTrustedProxy(String ip) {
        byte[] addr = parseIpLiteral(ip);
        if (addr == null) {
            return false;
        }
        for (Cidr cidr : trustedProxies) {
            if (cidr.contains(addr)) {
                return true;
            }
        }
        return false;
    }

    /** Parses an IPv4/IPv6 literal without ever performing a DNS lookup; returns null if not a literal. */
    private static byte[] parseIpLiteral(String value) {
        if (value == null) {
            return null;
        }
        String v = value.trim();
        boolean v4 = IPV4_LITERAL.matcher(v).matches();
        boolean v6 = v.indexOf(':') >= 0 && IPV6_CHARS.matcher(v).matches();
        if (!v4 && !v6) {
            return null;
        }
        try {
            return InetAddress.getByName(v).getAddress(); // IPv4-mapped IPv6 is unwrapped to 4 bytes
        } catch (Exception e) {
            return null;
        }
    }

    static List<Cidr> parseCidrs(String csv) {
        List<Cidr> result = new ArrayList<>();
        for (String raw : csv.split(",")) {
            String entry = raw.trim();
            if (entry.isEmpty()) {
                continue;
            }
            String[] parts = entry.split("/", 2);
            byte[] network = parseIpLiteral(parts[0]);
            if (network == null) {
                throw new IllegalArgumentException("Invalid kidstoon.security.trusted-proxy-cidrs entry: " + entry);
            }
            int bits = parts.length == 2 ? Integer.parseInt(parts[1].trim()) : network.length * 8;
            if (bits < 0 || bits > network.length * 8) {
                throw new IllegalArgumentException("Invalid prefix length in trusted-proxy-cidrs entry: " + entry);
            }
            result.add(new Cidr(network, bits));
        }
        return result;
    }

    record Cidr(byte[] network, int prefixBits) {
        boolean contains(byte[] addr) {
            if (addr.length != network.length) {
                return false;
            }
            int fullBytes = prefixBits / 8;
            for (int i = 0; i < fullBytes; i++) {
                if (addr[i] != network[i]) {
                    return false;
                }
            }
            int rem = prefixBits % 8;
            if (rem == 0) {
                return true;
            }
            int mask = (0xFF << (8 - rem)) & 0xFF;
            return (addr[fullBytes] & mask) == (network[fullBytes] & mask);
        }
    }
}
