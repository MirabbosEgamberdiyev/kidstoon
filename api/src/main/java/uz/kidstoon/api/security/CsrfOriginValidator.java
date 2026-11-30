package uz.kidstoon.api.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.net.URI;
import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates Origin/Referer against configured CORS origins on cookie-authenticated endpoints
 * to prevent Cross-Site Request Forgery even if SameSite policies vary.
 */
@Component
public class CsrfOriginValidator {

    private final Set<String> allowedOrigins;

    public CsrfOriginValidator(
            @Value("${kidstoon.security.cors.allowed-origins:http://localhost:3000,http://localhost:3001,http://localhost:5173,http://localhost:80,https://app.kidstoon.uz,https://admin.kidstoon.uz}") String originsCsv
    ) {
        this.allowedOrigins = Arrays.stream(originsCsv.split(","))
                .map(String::trim)
                .filter(s -> !s.isBlank() && !"*".equals(s))
                .map(CsrfOriginValidator::normalizeOrigin)
                .collect(Collectors.toUnmodifiableSet());
    }

    public void validateOriginForCookie(HttpServletRequest request, boolean requireOriginHeader) {
        String candidate = request.getHeader("Origin");
        if (candidate == null || candidate.isBlank()) {
            candidate = extractOriginFromReferer(request.getHeader("Referer"));
        }

        if (candidate == null || candidate.isBlank()) {
            if (requireOriginHeader) {
                throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Missing Origin header for cookie request");
            }
            return;
        }

        String normalized = normalizeOrigin(candidate);
        if (!allowedOrigins.contains(normalized)) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Cross-origin request denied for origin: " + normalized);
        }
    }

    private static String extractOriginFromReferer(String referer) {
        if (referer == null || referer.isBlank()) {
            return null;
        }
        try {
            URI uri = URI.create(referer.trim());
            if (uri.getScheme() == null || uri.getHost() == null) {
                return null;
            }
            int port = uri.getPort();
            return port > 0
                    ? uri.getScheme() + "://" + uri.getHost() + ":" + port
                    : uri.getScheme() + "://" + uri.getHost();
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private static String normalizeOrigin(String origin) {
        String trimmed = origin.trim().toLowerCase(Locale.ROOT);
        return trimmed.endsWith("/") ? trimmed.substring(0, trimmed.length() - 1) : trimmed;
    }
}
