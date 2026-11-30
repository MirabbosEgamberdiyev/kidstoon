package uz.kidstoon.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.argon2.Argon2PasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import uz.kidstoon.api.dto.AuthDtos.LoginRequest;
import uz.kidstoon.api.dto.AuthDtos.LoginResponse;
import uz.kidstoon.api.dto.AuthDtos.RefreshTokenRequest;
import uz.kidstoon.api.dto.AuthDtos.SignUpRequest;
import uz.kidstoon.api.security.RefreshTokenService;
import uz.kidstoon.api.service.AuthService;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class AuthLockoutAndRefreshIT {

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

    @Autowired
    private AuthService authService;

    @Autowired
    private RefreshTokenService refreshTokenService;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private TenantRepository tenantRepository;

    @Autowired
    private MembershipRepository membershipRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private LoginResponse signUpUniqueUser(String emailPrefix) {
        String email = emailPrefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@kidstoon.uz";
        return authService.signUp(SignUpRequest.builder()
                .email(email)
                .password("StrongPass_2026!")
                .displayName("Test Creator")
                .tenantName("Test Studio")
                .ageConfirmed18Plus(true)
                .termsAccepted(true)
                .build(), "127.0.0.1", "JUnit");
    }

    @Test
    @DisplayName("P1-2: 5 failed login attempts must persist in DB and lock the account")
    void loginFailurePersistsAttemptsAndLocksAccount() {
        LoginResponse signedUp = signUpUniqueUser("lockout");
        String email = signedUp.getUser().getEmail();

        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.login(new LoginRequest(email, "WrongPassword!"), "127.0.0.1", "JUnit"))
                    .isInstanceOf(KidsToonException.class);
        }

        UserAccount lockedUser = userAccountRepository.findByEmailIgnoreCase(email).orElseThrow();
        assertThat(lockedUser.getFailedLoginAttempts()).isGreaterThanOrEqualTo(5);
        assertThat(lockedUser.getLockedUntil()).isNotNull();

        // Valid password must ALSO fail while account is locked
        assertThatThrownBy(() -> authService.login(new LoginRequest(email, "StrongPass_2026!"), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("P1-2: Refresh reuse revokes all active sessions without rolling back, and concurrent refresh allows only 1 winner")
    void refreshReuseRevokesSessionsAndSerializesConcurrency() throws Exception {
        LoginResponse signedUp = signUpUniqueUser("reuse");
        String token1 = signedUp.getRefreshToken();

        // 1. Rotate token1 -> token2
        var rotated = refreshTokenService.rotateRefreshToken(token1, "127.0.0.1", "JUnit");
        String token2 = rotated.newRawRefreshToken();

        // 2. Replay token1 -> must detect reuse and permanently revoke token2 too
        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken(token1, "127.0.0.1", "Attacker"))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        // token2 MUST be revoked now!
        assertThatThrownBy(() -> refreshTokenService.rotateRefreshToken(token2, "127.0.0.1", "Victim"))
                .isInstanceOf(KidsToonException.class);

        // 3. Concurrency race with a fresh user token
        LoginResponse fresh = signUpUniqueUser("race");
        String raceToken = fresh.getRefreshToken();

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        AtomicInteger successes = new AtomicInteger(0);
        AtomicInteger failures = new AtomicInteger(0);

        List<Future<?>> futures = new ArrayList<>();
        for (int i = 0; i < 2; i++) {
            futures.add(pool.submit(() -> {
                ready.countDown();
                try {
                    start.await();
                    refreshTokenService.rotateRefreshToken(raceToken, "127.0.0.1", "Concurrent");
                    successes.incrementAndGet();
                } catch (KidsToonException ex) {
                    failures.incrementAndGet();
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
            }));
        }
        ready.await();
        start.countDown();
        for (Future<?> f : futures) {
            f.get();
        }
        pool.shutdown();

        assertThat(successes.get()).isEqualTo(1);
        assertThat(failures.get()).isEqualTo(1);
    }

    @Test
    @DisplayName("P1-7: Refresh and login must reject removed membership, SUSPENDED user, and SUSPENDED tenant without VIEWER fallback")
    void refreshAndLoginMustEnforceMembershipAndStatus() {
        LoginResponse signedUp = signUpUniqueUser("status");
        UUID userId = signedUp.getUser().getId();
        UUID tenantId = signedUp.getActiveTenant().getId();
        String refresh = signedUp.getRefreshToken();

        // 1. Suspend tenant -> refresh and login must reject with ACCESS_DENIED
        var tenant = tenantRepository.findById(tenantId).orElseThrow();
        tenant.setStatus(TenantStatus.SUSPENDED);
        tenantRepository.saveAndFlush(tenant);

        assertThatThrownBy(() -> authService.refreshToken(new RefreshTokenRequest(refresh), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        tenant = tenantRepository.findById(tenantId).orElseThrow();
        tenant.setStatus(TenantStatus.ACTIVE);
        tenantRepository.saveAndFlush(tenant);

        // 2. Suspend user -> refresh and login must reject
        UserAccount user = userAccountRepository.findById(userId).orElseThrow();
        user.setStatus(UserAccountStatus.SUSPENDED);
        userAccountRepository.saveAndFlush(user);
        String suspendedEmail = user.getEmail();

        assertThatThrownBy(() -> authService.refreshToken(new RefreshTokenRequest(refresh), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);
        assertThatThrownBy(() -> authService.login(new LoginRequest(suspendedEmail, "StrongPass_2026!"), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        var reactivatedUser = userAccountRepository.findById(userId).orElseThrow();
        reactivatedUser.setStatus(UserAccountStatus.ACTIVE);
        userAccountRepository.saveAndFlush(reactivatedUser);

        // 3. Remove membership -> refresh must reject with ACCESS_DENIED (NO VIEWER fallback)
        var membership = membershipRepository.findByTenantIdAndUserId(tenantId, userId).orElseThrow();
        membershipRepository.delete(membership);
        membershipRepository.flush();

        assertThatThrownBy(() -> authService.refreshToken(new RefreshTokenRequest(refresh), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);
    }

    @Test
    @DisplayName("OWASP Argon2id (>=19MiB) & anti-enumeration on signup")
    void argon2idParametersAndSignupAntiEnumeration() {
        String encoded = passwordEncoder.encode("StrongPass_2026!");
        assertThat(encoded).contains("$m=19456,");

        LoginResponse signedUp = signUpUniqueUser("enum");
        String existingEmail = signedUp.getUser().getEmail();

        // Duplicate signup must NOT echo email back
        assertThatThrownBy(() -> authService.signUp(SignUpRequest.builder()
                .email(existingEmail)
                .password("StrongPass_2026!")
                .displayName("Other User")
                .ageConfirmed18Plus(true)
                .termsAccepted(true)
                .build(), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class)
                .satisfies(ex -> assertThat(ex.getMessage()).doesNotContain(existingEmail));

        // Consent must be explicit: omitted flags default to false and are rejected
        assertThatThrownBy(() -> authService.signUp(SignUpRequest.builder()
                .email("noconsent-" + System.nanoTime() + "@test.local")
                .password("StrongPass_2026!")
                .displayName("No Consent")
                .build(), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class);

        // Legacy m=16384 hash must automatically upgrade to m=19456 upon successful login
        Argon2PasswordEncoder legacyEncoder = Argon2PasswordEncoder.defaultsForSpringSecurity_v5_8();
        UserAccount user = userAccountRepository.findByEmailIgnoreCase(existingEmail).orElseThrow();
        user.setPasswordHash(legacyEncoder.encode("StrongPass_2026!"));
        userAccountRepository.saveAndFlush(user);

        authService.login(new LoginRequest(existingEmail, "StrongPass_2026!"), "127.0.0.1", "JUnit");
        UserAccount upgraded = userAccountRepository.findByEmailIgnoreCase(existingEmail).orElseThrow();
        assertThat(upgraded.getPasswordHash()).contains("$m=19456,");
    }
}
