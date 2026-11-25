package uz.kidstoon.api.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.springframework.test.util.ReflectionTestUtils;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.RefreshToken;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.RefreshTokenRepository;
import uz.kidstoon.domain.repository.StaffRefreshTokenRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class RefreshTokenServiceTest {

    private RefreshTokenRepository repository;
    private RefreshTokenService service;

    @BeforeEach
    void setUp() {
        repository = Mockito.mock(RefreshTokenRepository.class);
        JwtProperties jwtProps = new JwtProperties(
                "TestOnlySigningSecretKeyAtLeast32BytesLongForUnitTesting2026!",
                15, 30, 8,
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                "v1", "", false
        );
        service = new RefreshTokenService(
                repository,
                new RefreshTokenRevocationService(repository, Mockito.mock(StaffRefreshTokenRepository.class)),
                jwtProps
        );
    }

    @Test
    @DisplayName("Should create and persist refresh token with SHA-256 hash")
    void shouldCreateRefreshToken() {
        UserAccount user = UserAccount.builder().email("test@kidstoon.uz").build();
        user.setId(UUID.randomUUID());
        Tenant tenant = Tenant.builder().name("My Studio").build();
        tenant.setId(UUID.randomUUID());

        String rawToken = service.createRefreshToken(user, tenant, "127.0.0.1", "Mozilla");
        assertThat(rawToken).isNotBlank();

        ArgumentCaptor<RefreshToken> captor = ArgumentCaptor.forClass(RefreshToken.class);
        verify(repository).save(captor.capture());

        RefreshToken saved = captor.getValue();
        assertThat(saved.getTokenHash()).isEqualTo(HashUtils.sha256(rawToken.getBytes()));
        assertThat(saved.isRevoked()).isFalse();
        assertThat(saved.getExpiresAt()).isAfter(Instant.now());
    }

    @Test
    @DisplayName("Should detect token reuse, revoke all sessions, and throw security exception")
    void shouldDetectTokenReuse() {
        UUID userId = UUID.randomUUID();
        UserAccount user = UserAccount.builder().email("victim@kidstoon.uz").build();
        user.setId(userId);
        Tenant tenant = Tenant.builder().name("Victim Studio").build();
        tenant.setId(UUID.randomUUID());

        String rawToken = "stolen-raw-token";
        String tokenHash = HashUtils.sha256(rawToken.getBytes());

        // Token is ALREADY revoked!
        RefreshToken stolenToken = RefreshToken.builder()
                .user(user)
                .tenant(tenant)
                .tokenHash(tokenHash)
                .jti(UUID.randomUUID().toString())
                .revoked(true)
                .expiresAt(Instant.now().plus(10, ChronoUnit.DAYS))
                .build();

        when(repository.findWithLockByTokenHash(tokenHash)).thenReturn(Optional.of(stolenToken));

        RefreshToken activeToken1 = RefreshToken.builder().user(user).revoked(false).build();
        when(repository.findByUserIdAndRevokedFalse(userId)).thenReturn(List.of(activeToken1));

        assertThatThrownBy(() -> service.rotateRefreshToken(rawToken, "192.168.1.1", "HackerBot"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Refresh token reuse detected");

        // Verify active sessions were invalidated
        assertThat(activeToken1.isRevoked()).isTrue();
        verify(repository).saveAll(any());
    }
}
