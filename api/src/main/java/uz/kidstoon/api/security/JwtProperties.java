package uz.kidstoon.api.security;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "kidstoon.security")
public record JwtProperties(
        @NotBlank(message = "kidstoon.security.jwt-secret must not be blank")
        @Size(min = 32, message = "kidstoon.security.jwt-secret must be at least 32 characters long")
        String jwtSecret,

        @Positive(message = "kidstoon.security.jwt-access-expiration-minutes must be positive")
        int jwtAccessExpirationMinutes,

        @Positive(message = "kidstoon.security.jwt-refresh-expiration-days must be positive")
        int jwtRefreshExpirationDays,

        @Positive(message = "kidstoon.security.staff-session-absolute-hours must be positive")
        int staffSessionAbsoluteHours,

        @NotBlank(message = "kidstoon.security.token-encryption-key must not be blank")
        String tokenEncryptionKey,

        String tokenEncryptionKeyId,

        String previousTokenEncryptionKeys,

        boolean cookieSecure
) {
    public JwtProperties {
        if (jwtAccessExpirationMinutes <= 0) {
            jwtAccessExpirationMinutes = 15;
        }
        if (jwtRefreshExpirationDays <= 0) {
            jwtRefreshExpirationDays = 7;
        }
        if (staffSessionAbsoluteHours <= 0) {
            staffSessionAbsoluteHours = 8;
        }
        if (tokenEncryptionKeyId == null || tokenEncryptionKeyId.isBlank()) {
            tokenEncryptionKeyId = "primary-key-v1";
        }
    }
}
