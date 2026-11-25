package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.StaffUserStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.StaffRefreshToken;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.repository.StaffRefreshTokenRepository;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

/**
 * Manages rotating staff refresh tokens with reuse detection and an enforced
 * non-extendable absolute session lifetime (default 8 hours).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StaffRefreshTokenService {

    private final StaffRefreshTokenRepository staffRefreshTokenRepository;
    private final RefreshTokenRevocationService revocationService;
    private final JwtProperties jwtProperties;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Transactional
    public String createStaffRefreshToken(StaffUser staff, String ip, String userAgent) {
        String rawToken = generateRandomTokenString();
        String tokenHash = HashUtils.sha256(rawToken.getBytes(StandardCharsets.UTF_8));
        Instant absoluteExpiry = Instant.now().plus(jwtProperties.staffSessionAbsoluteHours(), ChronoUnit.HOURS);

        StaffRefreshToken entity = StaffRefreshToken.builder()
                .staff(staff)
                .tokenHash(tokenHash)
                .jti(UUID.randomUUID().toString())
                .sessionExpiresAt(absoluteExpiry)
                .expiresAt(absoluteExpiry)
                .revoked(false)
                .ip(ip)
                .userAgent(userAgent)
                .build();

        staffRefreshTokenRepository.save(entity);
        return rawToken;
    }

    @Transactional
    public StaffRefreshRotationResult rotateStaffRefreshToken(String rawToken, String ip, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Staff refresh token is missing");
        }

        String tokenHash = HashUtils.sha256(rawToken.getBytes(StandardCharsets.UTF_8));
        Optional<StaffRefreshToken> tokenOpt = staffRefreshTokenRepository.findWithLockByTokenHash(tokenHash);
        if (tokenOpt.isEmpty()) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid staff refresh token");
        }

        StaffRefreshToken token = tokenOpt.get();
        StaffUser staff = token.getStaff();

        if (token.isRevoked()) {
            log.warn("SECURITY ALERT: Staff refresh token reuse detected for staff {}! Revoking all staff sessions.",
                    staff.getId());
            revocationService.revokeAllStaffSessionsInNewTx(staff.getId());
            throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                    "Security violation: Staff refresh token reuse detected. All sessions terminated.");
        }

        Instant now = Instant.now();
        if (token.getSessionExpiresAt().isBefore(now) || token.getExpiresAt().isBefore(now)) {
            token.setRevoked(true);
            token.setRevokedAt(now);
            staffRefreshTokenRepository.save(token);
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Staff session has expired");
        }

        if (staff.getStatus() != StaffUserStatus.ACTIVE || !staff.isMfaEnabled()
                || staff.isMustChangePassword() || staff.getMfaSecret() == null) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Staff account is inactive or MFA unconfigured");
        }

        String newRawToken = generateRandomTokenString();
        String newTokenHash = HashUtils.sha256(newRawToken.getBytes(StandardCharsets.UTF_8));

        token.setRevoked(true);
        token.setRevokedAt(now);
        token.setReplacedByTokenHash(newTokenHash);
        staffRefreshTokenRepository.save(token);

        // Preserve original sessionExpiresAt so the 8h absolute cap cannot be extended via refresh
        StaffRefreshToken next = StaffRefreshToken.builder()
                .staff(staff)
                .tokenHash(newTokenHash)
                .jti(UUID.randomUUID().toString())
                .sessionExpiresAt(token.getSessionExpiresAt())
                .expiresAt(token.getSessionExpiresAt())
                .revoked(false)
                .ip(ip)
                .userAgent(userAgent)
                .build();
        staffRefreshTokenRepository.save(next);

        return new StaffRefreshRotationResult(newRawToken, staff);
    }

    @Transactional
    public void revokeStaffToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return;
        }
        String tokenHash = HashUtils.sha256(rawToken.getBytes(StandardCharsets.UTF_8));
        staffRefreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            token.setRevoked(true);
            token.setRevokedAt(Instant.now());
            staffRefreshTokenRepository.save(token);
        });
    }

    private String generateRandomTokenString() {
        byte[] randomBytes = new byte[48];
        RANDOM.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }

    public record StaffRefreshRotationResult(String rawToken, StaffUser staff) {
    }
}
