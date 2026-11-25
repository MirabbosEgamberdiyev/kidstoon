package uz.kidstoon.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import uz.kidstoon.api.dto.AuthDtos.*;
import uz.kidstoon.api.service.AuthService;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.StaffUserStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.config.BootstrapAdminRunner;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.StaffUserRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@ActiveProfiles("test")
@Testcontainers
class MfaAndStaffBootstrapIT {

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
    private StaffService staffService;

    @Autowired
    private BootstrapAdminRunner bootstrapAdminRunner;

    @Autowired
    private UserAccountRepository userAccountRepository;

    @Autowired
    private StaffUserRepository staffUserRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String uniqueEmail(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 8) + "@kidstoon.uz";
    }

    private static String computeTotp(String base32Secret, long stepOffset) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        String clean = base32Secret.trim().toUpperCase().replaceAll("[^A-Z2-7]", "");
        byte[] key = new byte[clean.length() * 5 / 8];
        int buffer = 0, bitsLeft = 0, idx = 0;
        for (int i = 0; i < clean.length(); i++) {
            buffer = (buffer << 5) | alphabet.indexOf(clean.charAt(i));
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                key[idx++] = (byte) ((buffer >> bitsLeft) & 0xFF);
            }
        }
        try {
            long step = (Instant.now().getEpochSecond() / 30L) + stepOffset;
            byte[] data = ByteBuffer.allocate(8).putLong(step).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0x0F;
            int bin = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return String.format("%06d", bin % 1_000_000);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("P0-3: MFA setup/enable encrypts secret, hashes recovery codes, blocks TOTP replay, and caps ticket attempts at 5")
    void mfaHardeningProtectsSecretRecoveryCodesReplayAndBruteForce() {
        String email = uniqueEmail("mfa-hardening");
        LoginResponse signedUp = authService.signUp(SignUpRequest.builder()
                .email(email)
                .password("StrongPass_2026!")
                .displayName("MFA User")
                .tenantName("MFA Studio")
                .ageConfirmed18Plus(true)
                .termsAccepted(true)
                .build(), "127.0.0.1", "JUnit");
        UUID userId = signedUp.getUser().getId();

        // Enable without prior setup must fail
        assertThatThrownBy(() -> authService.enableMfa(userId, new MfaEnableRequest("123456")))
                .isInstanceOf(KidsToonException.class);

        MfaSetupResponse setup = authService.setupMfa(userId);
        assertThat(setup.getSecret()).isNotBlank();
        assertThat(setup.getRecoveryCodes()).hasSize(10);

        UserAccount pendingUser = userAccountRepository.findById(userId).orElseThrow();
        assertThat(pendingUser.getPendingMfaSecret()).isNotEqualTo(setup.getSecret()).contains(":");
        assertThat(pendingUser.getPendingRecoveryCodes()).doesNotContainAnyElementsOf(setup.getRecoveryCodes());

        // Use stepOffset -1 on enable so stepOffset 0 & +1 remain unused for challenge tests
        String enableCode = computeTotp(setup.getSecret(), -1);
        authService.enableMfa(userId, new MfaEnableRequest(enableCode));

        UserAccount saved = userAccountRepository.findById(userId).orElseThrow();
        assertThat(saved.isMfaEnabled()).isTrue();
        assertThat(saved.getPendingMfaSecret()).isNull();
        assertThat(saved.getMfaSecret()).isNotEqualTo(setup.getSecret()).contains(":");
        assertThat(saved.getRecoveryCodes()).doesNotContainAnyElementsOf(setup.getRecoveryCodes());

        // Ticket 1: 5 wrong attempts must invalidate the ticket even if valid code is later presented
        LoginResponse mfaChallenge1 = authService.login(new LoginRequest(email, "StrongPass_2026!"), "127.0.0.1", "JUnit");
        assertThat(mfaChallenge1.isMfaRequired()).isTrue();
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> authService.verifyMfa(
                    new MfaVerifyRequest(mfaChallenge1.getMfaToken(), "000001", null), "127.0.0.1", "JUnit"))
                    .isInstanceOf(KidsToonException.class);
        }
        String freshCode = computeTotp(setup.getSecret(), 0);
        assertThatThrownBy(() -> authService.verifyMfa(
                new MfaVerifyRequest(mfaChallenge1.getMfaToken(), freshCode, null), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        // Ticket 2: Valid current-window code works once, and same code CANNOT be replayed
        LoginResponse mfaChallenge2 = authService.login(new LoginRequest(email, "StrongPass_2026!"), "127.0.0.1", "JUnit");
        LoginResponse ok = authService.verifyMfa(
                new MfaVerifyRequest(mfaChallenge2.getMfaToken(), freshCode, null), "127.0.0.1", "JUnit");
        assertThat(ok.getToken()).isNotBlank();

        LoginResponse mfaChallenge3 = authService.login(new LoginRequest(email, "StrongPass_2026!"), "127.0.0.1", "JUnit");
        assertThatThrownBy(() -> authService.verifyMfa(
                new MfaVerifyRequest(mfaChallenge3.getMfaToken(), freshCode, null), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class);

        // Ticket 4: Recovery code works once, then is consumed and cannot be reused
        String recoveryCode = setup.getRecoveryCodes().get(0);
        LoginResponse mfaChallenge4 = authService.login(new LoginRequest(email, "StrongPass_2026!"), "127.0.0.1", "JUnit");
        LoginResponse recovered = authService.verifyMfa(
                new MfaVerifyRequest(mfaChallenge4.getMfaToken(), null, recoveryCode), "127.0.0.1", "JUnit");
        assertThat(recovered.getToken()).isNotBlank();

        LoginResponse mfaChallenge5 = authService.login(new LoginRequest(email, "StrongPass_2026!"), "127.0.0.1", "JUnit");
        assertThatThrownBy(() -> authService.verifyMfa(
                new MfaVerifyRequest(mfaChallenge5.getMfaToken(), null, recoveryCode), "127.0.0.1", "JUnit"))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("P1-4: V11 seed staff disabled, BootstrapAdminRunner enforces strong password, and first-login enrollment works without null-secret bypass")
    void seedStaffDisabledBootstrapAndFirstLoginEnrollment() {
        StaffUser seedStaff = staffUserRepository.findByEmailIgnoreCase("staff@kidstoon.uz").orElseThrow();
        StaffUser seedAdmin = staffUserRepository.findByEmailIgnoreCase("admin@kidstoon.uz").orElseThrow();

        assertThat(seedStaff.getStatus()).isEqualTo(StaffUserStatus.DISABLED);
        assertThat(seedAdmin.getStatus()).isEqualTo(StaffUserStatus.DISABLED);

        assertThatThrownBy(() -> staffService.login(new StaffLoginRequest("admin@kidstoon.uz", "KidstoonAdmin2026!")))
                .isInstanceOf(KidsToonException.class)
                .extracting(e -> ((KidsToonException) e).getErrorCode())
                .isEqualTo(ErrorCode.ACCESS_DENIED);

        // Bootstrap rejects short or sample passwords
        assertThatThrownBy(() -> bootstrapAdminRunner.provisionIfAbsent(uniqueEmail("weak"), "short", "Weak Admin"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> bootstrapAdminRunner.provisionIfAbsent(uniqueEmail("sample"), "KidstoonAdmin2026!", "Sample Admin"))
                .isInstanceOf(IllegalStateException.class);

        String bootstrapEmail = uniqueEmail("superadmin");
        StaffUser created = bootstrapAdminRunner.provisionIfAbsent(bootstrapEmail, "InitialBootstrapPass_2026!#9", "Initial Admin");
        assertThat(created.getRole()).isEqualTo(StaffRole.SUPERADMIN);
        assertThat(created.isMustChangePassword()).isTrue();
        assertThat(created.getMfaSecret()).isNull();

        // First login issues enrollment ticket (not regular mfa ticket) & regular verifyStaffMfa cannot bypass enrollment
        StaffLoginResponse loginStep1 = staffService.login(new StaffLoginRequest(bootstrapEmail, "InitialBootstrapPass_2026!#9"));
        assertThat(loginStep1.isEnrollmentRequired()).isTrue();
        assertThat(loginStep1.isMustChangePassword()).isTrue();

        assertThatThrownBy(() -> staffService.verifyStaffMfa(new StaffMfaRequest(loginStep1.getMfaToken(), "000000")))
                .isInstanceOf(KidsToonException.class);

        StaffEnrollSetupResponse enrollSetup = staffService.setupStaffEnrollment(new StaffEnrollSetupRequest(loginStep1.getMfaToken()));
        assertThat(enrollSetup.getSecret()).isNotBlank();
        String enrollOtp = computeTotp(enrollSetup.getSecret(), -1);

        StaffLoginResponse enrolled = staffService.completeStaffEnrollment(
                new StaffEnrollCompleteRequest(loginStep1.getMfaToken(), "RotatedSuperAdminPass_2026!#9", enrollOtp));
        assertThat(enrolled.getToken()).isNotBlank();
        assertThat(enrolled.isEnrollmentRequired()).isFalse();

        // Subsequent login uses rotated password + encrypted TOTP without enrollment
        StaffLoginResponse login2 = staffService.login(new StaffLoginRequest(bootstrapEmail, "RotatedSuperAdminPass_2026!#9"));
        assertThat(login2.isEnrollmentRequired()).isFalse();
        assertThat(login2.isMfaRequired()).isTrue();
        String loginOtp = computeTotp(enrollSetup.getSecret(), 0);
        StaffLoginResponse mfaOk = staffService.verifyStaffMfa(new StaffMfaRequest(login2.getMfaToken(), loginOtp));
        assertThat(mfaOk.getToken()).isNotBlank();
    }
}
