package uz.kidstoon.api.service;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import uz.kidstoon.api.dto.AuthDtos.ResetPasswordRequest;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.api.security.MfaAttemptService;
import uz.kidstoon.api.security.RefreshTokenService;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.security.EnvelopeEncryptionService;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.UserAuthToken.Purpose;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServicePasswordResetTest {

    @Mock private UserAccountRepository userRepository;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private RefreshTokenService refreshTokenService;
    @Mock private AccountTokenService accountTokenService;
    @Mock private AccountMailService accountMailService;
    @Mock private TenantRepository tenantRepository;
    @Mock private MembershipRepository membershipRepository;
    @Mock private JwtTokenProvider tokenProvider;
    @Mock private TotpService totpService;
    @Mock private LoginAttemptService loginAttemptService;
    @Mock private EnvelopeEncryptionService encryptionService;
    @Mock private MfaAttemptService mfaAttemptService;

    @InjectMocks
    private AuthService authService;

    private UserAccount activeUser() {
        UserAccount u = UserAccount.builder().email("kid@kidstoon.uz").status(UserAccountStatus.ACTIVE)
                .failedLoginAttempts(5).lockedUntil(Instant.now().plusSeconds(600)).build();
        u.setId(UUID.randomUUID());
        return u;
    }

    @Test
    @DisplayName("forgotPassword: unknown email silently does nothing (no token, no mail, no exception)")
    void forgotUnknownEmail() {
        when(userRepository.findByEmailIgnoreCase("nobody@kidstoon.uz")).thenReturn(Optional.empty());
        authService.forgotPassword("nobody@kidstoon.uz");
        verifyNoInteractions(accountTokenService, accountMailService);
    }

    @Test
    @DisplayName("forgotPassword: known active user gets a token and an email")
    void forgotKnownEmail() {
        UserAccount u = activeUser();
        when(userRepository.findByEmailIgnoreCase("kid@kidstoon.uz")).thenReturn(Optional.of(u));
        when(accountTokenService.isInCooldown(u, Purpose.PASSWORD_RESET)).thenReturn(false);
        when(accountTokenService.issue(u, Purpose.PASSWORD_RESET)).thenReturn("raw");
        authService.forgotPassword(" kid@kidstoon.uz ");
        verify(accountMailService).sendPasswordReset(u, "raw");
    }

    @Test
    @DisplayName("forgotPassword: cooldown and inactive accounts are skipped silently")
    void forgotCooldownAndInactive() {
        UserAccount u = activeUser();
        when(userRepository.findByEmailIgnoreCase("kid@kidstoon.uz")).thenReturn(Optional.of(u));
        when(accountTokenService.isInCooldown(u, Purpose.PASSWORD_RESET)).thenReturn(true);
        authService.forgotPassword("kid@kidstoon.uz");
        verify(accountTokenService, never()).issue(any(), any());

        UserAccount disabled = activeUser();
        disabled.setStatus(UserAccountStatus.SUSPENDED);
        when(userRepository.findByEmailIgnoreCase("x@kidstoon.uz")).thenReturn(Optional.of(disabled));
        authService.forgotPassword("x@kidstoon.uz");
        verify(accountMailService, never()).sendPasswordReset(any(), anyString());
    }

    @Test
    @DisplayName("resetPassword: valid token sets new hash, clears lockout and revokes every session")
    void resetValid() {
        UserAccount u = activeUser();
        when(accountTokenService.redeem("tok", Purpose.PASSWORD_RESET)).thenReturn(Optional.of(u));
        when(passwordEncoder.encode("NewStrongPass1")).thenReturn("HASH");

        authService.resetPassword(new ResetPasswordRequest("tok", "NewStrongPass1"));

        assertThat(u.getPasswordHash()).isEqualTo("HASH");
        assertThat(u.getFailedLoginAttempts()).isZero();
        assertThat(u.getLockedUntil()).isNull();
        verify(userRepository).save(u);
        verify(refreshTokenService).revokeAllUserSessions(u.getId());
    }

    @Test
    @DisplayName("resetPassword: invalid/expired/used token is rejected with one generic error and changes nothing")
    void resetInvalidToken() {
        when(accountTokenService.redeem("bad", Purpose.PASSWORD_RESET)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest("bad", "NewStrongPass1")))
                .isInstanceOfSatisfying(KidsToonException.class, e -> {
                    assertThat(e.getErrorCode()).isEqualTo(ErrorCode.VALIDATION_FAILED);
                    assertThat(e.getMessageKey()).isEqualTo("error.auth.tokenInvalid");
                });
        verifyNoInteractions(refreshTokenService);
        verify(userRepository, never()).save(any());
    }

    @Test
    @DisplayName("resetPassword: password policy (min 8) is enforced before the token is consumed")
    void resetWeakPassword() {
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest("tok", "short")))
                .isInstanceOf(KidsToonException.class);
        verifyNoInteractions(accountTokenService);
    }

    @Test
    @DisplayName("verifyEmail: valid token marks email verified; invalid token is rejected")
    void verifyEmail() {
        UserAccount u = activeUser();
        when(accountTokenService.redeem("ok", Purpose.EMAIL_VERIFICATION)).thenReturn(Optional.of(u));
        when(accountTokenService.redeem("no", Purpose.EMAIL_VERIFICATION)).thenReturn(Optional.empty());

        authService.verifyEmail("ok");
        assertThat(u.isEmailVerified()).isTrue();
        assertThatThrownBy(() -> authService.verifyEmail("no")).isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("resendVerification: already-verified users get no token")
    void resendSkipsVerified() {
        UserAccount u = activeUser();
        u.setEmailVerified(true);
        when(userRepository.findById(u.getId())).thenReturn(Optional.of(u));
        authService.resendVerification(u.getId());
        verifyNoInteractions(accountMailService);
    }
}
