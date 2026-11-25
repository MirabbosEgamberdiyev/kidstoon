package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.RefreshToken;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.RefreshTokenRepository;

import java.security.SecureRandom;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class RefreshTokenService {

    private final RefreshTokenRepository refreshTokenRepository;
    private final RefreshTokenRevocationService revocationService;
    private final JwtProperties jwtProperties;
    private static final SecureRandom RANDOM = new SecureRandom();

    @Transactional
    public String createRefreshToken(UserAccount user, Tenant tenant, String ip, String userAgent) {
        String rawToken = generateRandomTokenString();
        String tokenHash = HashUtils.sha256(rawToken.getBytes());
        String jti = UUID.randomUUID().toString();

        RefreshToken refreshToken = RefreshToken.builder()
                .user(user)
                .tenant(tenant)
                .tokenHash(tokenHash)
                .jti(jti)
                .expiresAt(Instant.now().plus(jwtProperties.jwtRefreshExpirationDays(), ChronoUnit.DAYS))
                .revoked(false)
                .ip(ip)
                .userAgent(userAgent)
                .build();

        refreshTokenRepository.save(refreshToken);
        return rawToken;
    }

    /**
     * Validates and rotates the refresh token with cryptographic reuse detection.
     */
    @Transactional
    public RefreshTokenResult rotateRefreshToken(String rawToken, String ip, String userAgent) {
        if (rawToken == null || rawToken.isBlank()) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Refresh token is missing");
        }

        String tokenHash = HashUtils.sha256(rawToken.getBytes());
        Optional<RefreshToken> tokenOpt = refreshTokenRepository.findWithLockByTokenHash(tokenHash);

        if (tokenOpt.isEmpty()) {
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Invalid refresh token");
        }

        RefreshToken token = tokenOpt.get();

        // 1. REUSE DETECTION: If this token was already revoked, someone is replaying an old token!
        if (token.isRevoked()) {
            log.warn("SECURITY ALERT: Refresh token reuse detected for user {}! Invalidating all active sessions.",
                    token.getUser().getId());
            revocationService.revokeAllUserSessionsInNewTx(token.getUser().getId());
            throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                    "Security violation: Refresh token reuse detected. All active sessions have been terminated.");
        }

        // 2. Expiration check
        if (token.getExpiresAt().isBefore(Instant.now())) {
            token.setRevoked(true);
            token.setRevokedAt(Instant.now());
            refreshTokenRepository.save(token);
            throw new KidsToonException(ErrorCode.UNAUTHORIZED, "Refresh token has expired");
        }

        // 3. Issue new rotating token
        String newRawToken = generateRandomTokenString();
        String newTokenHash = HashUtils.sha256(newRawToken.getBytes());
        String newJti = UUID.randomUUID().toString();

        // Mark old token revoked and linked to new token
        token.setRevoked(true);
        token.setRevokedAt(Instant.now());
        token.setReplacedByTokenHash(newTokenHash);
        refreshTokenRepository.save(token);

        // Save new token
        RefreshToken newToken = RefreshToken.builder()
                .user(token.getUser())
                .tenant(token.getTenant())
                .tokenHash(newTokenHash)
                .jti(newJti)
                .expiresAt(Instant.now().plus(jwtProperties.jwtRefreshExpirationDays(), ChronoUnit.DAYS))
                .revoked(false)
                .ip(ip)
                .userAgent(userAgent)
                .build();

        refreshTokenRepository.save(newToken);

        return new RefreshTokenResult(newRawToken, token.getUser(), token.getTenant());
    }

    @Transactional
    public void revokeToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) return;
        String tokenHash = HashUtils.sha256(rawToken.getBytes());
        refreshTokenRepository.findByTokenHash(tokenHash).ifPresent(token -> {
            token.setRevoked(true);
            token.setRevokedAt(Instant.now());
            refreshTokenRepository.save(token);
        });
    }

    @Transactional
    public void revokeAllUserSessions(UUID userId) {
        var activeTokens = refreshTokenRepository.findByUserIdAndRevokedFalse(userId);
        Instant now = Instant.now();
        for (RefreshToken t : activeTokens) {
            t.setRevoked(true);
            t.setRevokedAt(now);
        }
        refreshTokenRepository.saveAll(activeTokens);
    }

    private String generateRandomTokenString() {
        byte[] bytes = new byte[48];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    public record RefreshTokenResult(String newRawRefreshToken, UserAccount user, Tenant tenant) {
    }
}
