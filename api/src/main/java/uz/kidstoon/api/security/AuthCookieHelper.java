package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/**
 * Builds HttpOnly, SameSite=Strict refresh cookies for user-ui and admin-ui realms.
 */
@Component
@RequiredArgsConstructor
public class AuthCookieHelper {

    public static final String USER_REFRESH_COOKIE = "kidstoon_refresh_token";
    public static final String STAFF_REFRESH_COOKIE = "kidstoon_staff_refresh_token";

    private static final String USER_COOKIE_PATH = "/api/v1/auth";
    private static final String STAFF_COOKIE_PATH = "/api/v1/staff/auth";

    private final JwtProperties jwtProperties;

    public ResponseCookie userRefreshCookie(String rawToken) {
        return buildCookie(
                USER_REFRESH_COOKIE,
                rawToken,
                USER_COOKIE_PATH,
                Duration.ofDays(jwtProperties.jwtRefreshExpirationDays())
        );
    }

    public ResponseCookie clearUserRefreshCookie() {
        return buildCookie(USER_REFRESH_COOKIE, "", USER_COOKIE_PATH, Duration.ZERO);
    }

    public ResponseCookie staffRefreshCookie(String rawToken) {
        return buildCookie(
                STAFF_REFRESH_COOKIE,
                rawToken,
                STAFF_COOKIE_PATH,
                Duration.ofHours(jwtProperties.staffSessionAbsoluteHours())
        );
    }

    public ResponseCookie clearStaffRefreshCookie() {
        return buildCookie(STAFF_REFRESH_COOKIE, "", STAFF_COOKIE_PATH, Duration.ZERO);
    }

    private ResponseCookie buildCookie(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(jwtProperties.cookieSecure())
                .sameSite("Strict")
                .path(path)
                .maxAge(maxAge)
                .build();
    }
}
