package uz.kidstoon.api.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.UserAuthToken;
import uz.kidstoon.domain.entity.UserAuthToken.Purpose;
import uz.kidstoon.domain.repository.UserAuthTokenRepository;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountTokenServiceTest {

    @Mock
    private UserAuthTokenRepository repository;

    @InjectMocks
    private AccountTokenService service;

    private final UserAccount user = UserAccount.builder().email("a@b.uz").build();

    @Test
    @DisplayName("Raw tokens carry 256 bits of entropy, are URL-safe and unique")
    void rawTokensAre256BitAndUnique() {
        Set<String> seen = new HashSet<>();
        for (int i = 0; i < 200; i++) {
            String raw = AccountTokenService.generateRawToken();
            assertThat(Base64.getUrlDecoder().decode(raw)).hasSize(32);
            assertThat(seen.add(raw)).isTrue();
        }
    }

    @Test
    @DisplayName("hash is lowercase SHA-256 hex and deterministic")
    void hashIsSha256Hex() {
        assertThat(AccountTokenService.hash("abc"))
                .isEqualTo("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad");
    }

    @Test
    @DisplayName("issue stores only the hash with 30 min (reset) / 24 h (verify) TTL and supersedes older tokens")
    void issueStoresOnlyHashWithTtl() {
        for (Purpose purpose : Purpose.values()) {
            clearInvocations(repository);
            Instant before = Instant.now();
            String raw = service.issue(user, purpose);

            ArgumentCaptor<UserAuthToken> captor = ArgumentCaptor.forClass(UserAuthToken.class);
            verify(repository).save(captor.capture());
            UserAuthToken saved = captor.getValue();
            assertThat(saved.getTokenHash()).isEqualTo(AccountTokenService.hash(raw)).isNotEqualTo(raw).hasSize(64);
            Duration expected = purpose == Purpose.PASSWORD_RESET ? Duration.ofMinutes(30) : Duration.ofHours(24);
            assertThat(saved.getExpiresAt()).isBetween(before.plus(expected), Instant.now().plus(expected));
            verify(repository).invalidateOutstanding(eq(user.getId()), eq(purpose), any(Instant.class));
        }
    }

    private UserAuthToken stored(String raw, Instant expiresAt, Instant usedAt) {
        return UserAuthToken.builder().id(UUID.randomUUID()).user(user).purpose(Purpose.PASSWORD_RESET)
                .tokenHash(AccountTokenService.hash(raw)).expiresAt(expiresAt).usedAt(usedAt).build();
    }

    @Test
    @DisplayName("redeem succeeds for a valid token and consumes it atomically")
    void redeemValid() {
        String raw = AccountTokenService.generateRawToken();
        UserAuthToken t = stored(raw, Instant.now().plusSeconds(60), null);
        when(repository.findByTokenHashAndPurpose(AccountTokenService.hash(raw), Purpose.PASSWORD_RESET))
                .thenReturn(Optional.of(t));
        when(repository.consume(eq(t.getId()), any(Instant.class))).thenReturn(1);

        assertThat(service.redeem(raw, Purpose.PASSWORD_RESET)).contains(user);
    }

    @Test
    @DisplayName("redeem rejects expired, already-used, unknown, lost-race and malformed tokens")
    void redeemRejects() {
        String raw = AccountTokenService.generateRawToken();
        String h = AccountTokenService.hash(raw);

        UserAuthToken expired = stored(raw, Instant.now().minusSeconds(1), null);
        when(repository.findByTokenHashAndPurpose(h, Purpose.PASSWORD_RESET)).thenReturn(Optional.of(expired));
        assertThat(service.redeem(raw, Purpose.PASSWORD_RESET)).isEmpty();
        verify(repository, never()).consume(eq(expired.getId()), any(Instant.class));

        UserAuthToken used = stored(raw, Instant.now().plusSeconds(60), Instant.now());
        when(repository.findByTokenHashAndPurpose(h, Purpose.PASSWORD_RESET)).thenReturn(Optional.of(used));
        assertThat(service.redeem(raw, Purpose.PASSWORD_RESET)).isEmpty();
        verify(repository, never()).consume(eq(used.getId()), any(Instant.class));

        UserAuthToken raced = stored(raw, Instant.now().plusSeconds(60), null);
        when(repository.findByTokenHashAndPurpose(h, Purpose.PASSWORD_RESET)).thenReturn(Optional.of(raced));
        when(repository.consume(eq(raced.getId()), any(Instant.class))).thenReturn(0);
        assertThat(service.redeem(raw, Purpose.PASSWORD_RESET)).isEmpty();

        assertThat(service.redeem("unknown-token", Purpose.PASSWORD_RESET)).isEmpty();
        assertThat(service.redeem(null, Purpose.PASSWORD_RESET)).isEmpty();
        assertThat(service.redeem("  ", Purpose.PASSWORD_RESET)).isEmpty();
        assertThat(service.redeem("x".repeat(500), Purpose.PASSWORD_RESET)).isEmpty();
    }
}
