package uz.kidstoon.api.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.UserAuthToken;
import uz.kidstoon.domain.entity.UserAuthToken.Purpose;
import uz.kidstoon.domain.repository.UserAuthTokenRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/**
 * Issues and redeems single-use password-reset / email-verification tokens.
 * Raw tokens are 256-bit random values (URL-safe Base64) that are never persisted or logged;
 * only their SHA-256 hex digest is stored.
 */
@Service
@RequiredArgsConstructor
public class AccountTokenService {

    public static final Duration RESET_TTL = Duration.ofMinutes(30);
    public static final Duration VERIFY_TTL = Duration.ofHours(24);
    /** Minimum gap between two emitted tokens of the same purpose for one user (email flood protection). */
    public static final Duration ISSUE_COOLDOWN = Duration.ofSeconds(60);

    private static final int TOKEN_BYTES = 32;
    private static final int MAX_RAW_LENGTH = 128;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserAuthTokenRepository tokenRepository;

    public static Duration ttl(Purpose purpose) {
        return purpose == Purpose.PASSWORD_RESET ? RESET_TTL : VERIFY_TTL;
    }

    public static String hash(String rawToken) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(rawToken.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    public static String generateRawToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        RANDOM.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    /** True when a token of this purpose was already issued to the user inside the cooldown window. */
    @Transactional(readOnly = true)
    public boolean isInCooldown(UserAccount user, Purpose purpose) {
        return tokenRepository.existsByUserIdAndPurposeAndCreatedAtAfter(
                user.getId(), purpose, Instant.now().minus(ISSUE_COOLDOWN));
    }

    /** Supersedes older outstanding tokens of the purpose and returns a fresh raw token (shown only once). */
    @Transactional
    public String issue(UserAccount user, Purpose purpose) {
        Instant now = Instant.now();
        tokenRepository.invalidateOutstanding(user.getId(), purpose, now);
        tokenRepository.deleteExpiredBefore(now.minus(Duration.ofDays(7)));
        String raw = generateRawToken();
        tokenRepository.save(UserAuthToken.builder()
                .user(user)
                .purpose(purpose)
                .tokenHash(hash(raw))
                .expiresAt(now.plus(ttl(purpose)))
                .build());
        return raw;
    }

    /**
     * Validates and atomically consumes a token. Returns the owning user only for the single caller that
     * redeems a known, unexpired, unused token; every failure mode yields an empty result (no oracle).
     * Must run inside the caller's transaction so that later failures roll the consumption back.
     */
    @Transactional
    public Optional<UserAccount> redeem(String rawToken, Purpose purpose) {
        if (rawToken == null || rawToken.isBlank() || rawToken.length() > MAX_RAW_LENGTH) {
            return Optional.empty();
        }
        String computed = hash(rawToken.trim());
        Optional<UserAuthToken> found = tokenRepository.findByTokenHashAndPurpose(computed, purpose);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        UserAuthToken token = found.get();
        boolean equal = MessageDigest.isEqual(
                token.getTokenHash().getBytes(StandardCharsets.UTF_8), computed.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        if (!equal || token.getUsedAt() != null || !token.getExpiresAt().isAfter(now)) {
            return Optional.empty();
        }
        UserAccount user = token.getUser();
        if (tokenRepository.consume(token.getId(), now) != 1) {
            return Optional.empty();
        }
        return Optional.of(user);
    }
}
