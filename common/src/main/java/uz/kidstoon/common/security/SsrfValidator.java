package uz.kidstoon.common.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Set;

/**
 * OWASP ASVS Level 2 SSRF (Server-Side Request Forgery) protection validator.
 * Validates outbound webhook and media retrieval URLs against cloud metadata services,
 * private RFC 1918 networks, and loopback addresses.
 */
@Slf4j
@Component
public class SsrfValidator {

    private static final Set<String> ALLOWED_SCHEMES = Set.of("http", "https");

    // Well-known cloud metadata endpoints
    private static final Set<String> BLOCKED_HOSTS = Set.of(
            "localhost",
            "metadata.google.internal",
            "169.254.169.254",
            "fd00:ec2::254"
    );

    /**
     * Validates that the target URL is safe for outbound requests.
     * Throws KidsToonException if the URL targets a forbidden private or metadata IP.
     *
     * @param urlString Target URL to validate
     */
    public void validateSafeUrl(String urlString) {
        if (urlString == null || urlString.isBlank()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Target URL cannot be empty");
        }

        URI uri;
        try {
            uri = URI.create(urlString.trim());
        } catch (Exception e) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Invalid URL syntax: " + e.getMessage());
        }

        // 1. Validate Scheme
        String scheme = uri.getScheme();
        if (scheme == null || !ALLOWED_SCHEMES.contains(scheme.toLowerCase())) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Forbidden URL scheme: " + scheme + ". Only HTTP/HTTPS allowed.");
        }

        // 2. Validate Host
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "URL host is missing");
        }

        if (BLOCKED_HOSTS.contains(host.toLowerCase())) {
            log.warn("Blocked SSRF attempt targeting cloud metadata or localhost: {}", host);
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Forbidden host target: " + host);
        }

        // 3. Resolve DNS & Check for Private / Loopback IPs (Anti-DNS Rebinding)
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (isPrivateOrLocalAddress(address)) {
                    log.warn("Blocked SSRF attempt: host '{}' resolves to private IP '{}'", host, address.getHostAddress());
                    throw new KidsToonException(
                            ErrorCode.VALIDATION_FAILED,
                            "SSRF Security Violation: Host resolves to protected private IP address: " + address.getHostAddress()
                    );
                }
            }
        } catch (UnknownHostException e) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Could not resolve hostname: " + host);
        }
    }

    /**
     * Checks if an IP address belongs to loopback, link-local, site-local, or private RFC 1918 ranges.
     */
    public boolean isPrivateOrLocalAddress(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()) {
            return true;
        }

        if (address.isSiteLocalAddress()) {
            return true;
        }

        byte[] bytes = address.getAddress();

        // IPv4 Checks
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;

            // 10.0.0.0/8
            if (b0 == 10) return true;

            // 172.16.0.0/12 (172.16.0.0 - 172.31.255.255)
            if (b0 == 172 && (b1 >= 16 && b1 <= 31)) return true;

            // 192.168.0.0/16
            if (b0 == 192 && b1 == 168) return true;

            // 169.254.0.0/16 (Link Local & AWS/GCP Metadata)
            if (b0 == 169 && b1 == 254) return true;

            // 127.0.0.0/8 (Loopback)
            if (b0 == 127) return true;

            // 0.0.0.0/8
            if (b0 == 0) return true;
        }

        // IPv6 Unique Local (fc00::/7)
        if (bytes.length == 16) {
            int b0 = bytes[0] & 0xFF;
            if ((b0 & 0xFE) == 0xFC) {
                return true;
            }
        }

        return false;
    }
}
