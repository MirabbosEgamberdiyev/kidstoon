package uz.kidstoon.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import uz.kidstoon.api.dto.AuthDtos.LoginRequest;
import uz.kidstoon.api.dto.AuthDtos.LoginResponse;
import uz.kidstoon.api.dto.AuthDtos.RefreshTokenRequest;
import uz.kidstoon.api.dto.AuthDtos.ResetPasswordRequest;
import uz.kidstoon.api.dto.AuthDtos.SignUpRequest;
import uz.kidstoon.api.service.AccountMailService;
import uz.kidstoon.api.service.AccountTokenService;
import uz.kidstoon.api.service.AuthService;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.entity.UserAuthToken;
import uz.kidstoon.domain.repository.UserAccountRepository;
import uz.kidstoon.domain.repository.UserAuthTokenRepository;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class PasswordResetAndEmailVerificationIT {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockBean
    private ConnectionFactory rabbitConnectionFactory;

    @MockBean
    private AccountMailService accountMailService;

    @Autowired
    private AuthService authService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private UserAuthTokenRepository tokenRepository;

    private static final String OLD_PASSWORD = "StrongPass_2026!";
    private static final String NEW_PASSWORD = "BrandNewPass_2027!";

    private LoginResponse signUp(String email) {
        return authService.signUp(SignUpRequest.builder()
                .email(email)
                .password(OLD_PASSWORD)
                .displayName("Recovery Creator")
                .tenantName("Recovery Studio")
                .ageConfirmed18Plus(true)
                .termsAccepted(true)
                .build(), "127.0.0.1", "JUnit");
    }

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@kidstoon.uz";
    }

    private String captureVerificationToken() {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(accountMailService, atLeastOnce()).sendEmailVerification(any(UserAccount.class), captor.capture());
        return captor.getValue();
    }

    private String captureResetToken() {
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(accountMailService, atLeastOnce()).sendPasswordReset(any(UserAccount.class), captor.capture());
        return captor.getValue();
    }

    @Test
    @DisplayName("Email verification: signup sends a token, it verifies the account once, hash-only storage")
    void emailVerificationFlow() {
        reset(accountMailService);
        String email = uniqueEmail("verify");
        LoginResponse signedUp = signUp(email);
        assertThat(signedUp.getUser().isEmailVerified()).isFalse();

        String token = captureVerificationToken();
        assertThat(tokenRepository.findAll()).noneMatch(t -> token.equals(t.getTokenHash()));
        assertThat(tokenRepository.findAll())
                .anyMatch(t -> AccountTokenService.hash(token).equals(t.getTokenHash())
                        && t.getPurpose() == UserAuthToken.Purpose.EMAIL_VERIFICATION);

        assertThatThrownBy(() -> authService.verifyEmail("not-a-real-token")).isInstanceOf(KidsToonException.class);
        authService.verifyEmail(token);
        assertThat(userAccountRepository.findByEmailIgnoreCase(email).orElseThrow().isEmailVerified()).isTrue();

        // single use
        assertThatThrownBy(() -> authService.verifyEmail(token)).isInstanceOf(KidsToonException.class);

        // already verified: resend is a silent no-op
        reset(accountMailService);
        authService.resendVerification(signedUp.getUser().getId());
        verify(accountMailService, never()).sendEmailVerification(any(), anyString());
    }

    @Test
    @DisplayName("Password reset: full flow, single-use, lockout cleared, all refresh tokens revoked, old password dead")
    void passwordResetFlow() {
        reset(accountMailService);
        String email = uniqueEmail("reset");
        LoginResponse signedUp = signUp(email);
        String oldRefresh = signedUp.getRefreshToken();
        UUID userId = signedUp.getUser().getId();

        // simulate a locked account
        UserAccount locked = userAccountRepository.findById(userId).orElseThrow();
        locked.setFailedLoginAttempts(5);
        locked.setLockedUntil(Instant.now().plusSeconds(900));
        userAccountRepository.save(locked);

        // unknown email: identical silent behaviour, no mail
        reset(accountMailService);
        authService.forgotPassword("nobody-" + UUID.randomUUID() + "@kidstoon.uz");
        verify(accountMailService, never()).sendPasswordReset(any(), anyString());

        // known email: exactly one mail; immediate repeat is throttled
        authService.forgotPassword(email);
        authService.forgotPassword(email);
        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(accountMailService, times(1)).sendPasswordReset(any(UserAccount.class), captor.capture());
        String resetToken = captor.getValue();
        assertThat(tokenRepository.findAll()).noneMatch(t -> resetToken.equals(t.getTokenHash()));

        // policy + bogus token
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(resetToken, "short")))
                .isInstanceOf(KidsToonException.class);
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest("bogus", NEW_PASSWORD)))
                .isInstanceOf(KidsToonException.class);

        authService.resetPassword(new ResetPasswordRequest(resetToken, NEW_PASSWORD));

        UserAccount after = userAccountRepository.findById(userId).orElseThrow();
        assertThat(after.getFailedLoginAttempts()).isZero();
        assertThat(after.getLockedUntil()).isNull();

        // old refresh token no longer works
        assertThatThrownBy(() -> authService.refreshToken(new RefreshTokenRequest(oldRefresh), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class);

        // old password rejected, new password accepted
        assertThatThrownBy(() -> authService.login(new LoginRequest(email, OLD_PASSWORD), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class);
        assertThat(authService.login(new LoginRequest(email, NEW_PASSWORD), "127.0.0.1", "JUnit").getToken()).isNotBlank();

        // single use
        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(resetToken, "AnotherPass_2028!")))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("Password reset: an expired token is rejected and leaves the password untouched")
    void expiredAndSupersededTokens() {
        reset(accountMailService);
        String email = uniqueEmail("expire");
        signUp(email);
        reset(accountMailService);

        authService.forgotPassword(email);
        String first = captureResetToken();

        UserAuthToken stored = tokenRepository.findAll().stream()
                .filter(t -> AccountTokenService.hash(first).equals(t.getTokenHash())).findFirst().orElseThrow();
        stored.setExpiresAt(Instant.now().minusSeconds(5));
        tokenRepository.save(stored);

        assertThatThrownBy(() -> authService.resetPassword(new ResetPasswordRequest(first, NEW_PASSWORD)))
                .isInstanceOf(KidsToonException.class);

        // password must be unchanged after the failed attempt
        assertThat(authService.login(new LoginRequest(email, OLD_PASSWORD), "127.0.0.1", "JUnit").getToken()).isNotBlank();
    }
}
