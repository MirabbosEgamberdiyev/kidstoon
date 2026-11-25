package uz.kidstoon.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.StaffUserStatus;
import uz.kidstoon.common.security.EnvelopeEncryptionService;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.repository.StaffUserRepository;

import java.util.List;
import java.util.Set;

/**
 * Provisions an initial SUPERADMIN operator strictly from explicit CLI arguments or
 * environment variables ({@code BOOTSTRAP_ADMIN_EMAIL} + {@code BOOTSTRAP_ADMIN_PASSWORD}).
 * Replaces static V11 seed staff accounts; newly provisioned operators must rotate their
 * password and complete TOTP enrollment on first sign-in.
 */
@Slf4j
@Component
@Profile("!render")
@RequiredArgsConstructor
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 16;
    private static final Set<String> FORBIDDEN_PASSWORDS = Set.of(
            "kidstoonadmin2026!",
            "password",
            "changeme",
            "change_me",
            "admin123",
            "12345678"
    );

    private final StaffUserRepository staffUserRepository;
    private final PasswordEncoder passwordEncoder;
    private final TotpService totpService;
    private final EnvelopeEncryptionService encryptionService;
    private final Environment environment;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        boolean cliRequested = args != null && args.containsOption("kidstoon.bootstrap-admin");
        String email = getOptionOrEnv(args, "bootstrap-admin-email", "BOOTSTRAP_ADMIN_EMAIL");
        String password = getOptionOrEnv(args, "bootstrap-admin-password", "BOOTSTRAP_ADMIN_PASSWORD");
        String displayName = getOptionOrEnv(args, "bootstrap-admin-name", "BOOTSTRAP_ADMIN_DISPLAY_NAME");
        if (displayName == null || displayName.isBlank()) {
            displayName = "Platform Superadmin";
        }

        if (!cliRequested && (email == null || email.isBlank()) && (password == null || password.isBlank())) {
            return;
        }

        provisionIfAbsent(email, password, displayName);
    }

    @Transactional
    public StaffUser provisionIfAbsent(String email, String rawPassword, String displayName) {
        if (email == null || email.isBlank() || !email.contains("@")) {
            throw new IllegalStateException("Bootstrap admin failure: valid BOOTSTRAP_ADMIN_EMAIL is required.");
        }
        if (rawPassword == null || rawPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("Bootstrap admin failure: password must be at least " + MIN_PASSWORD_LENGTH + " characters.");
        }
        if (FORBIDDEN_PASSWORDS.contains(rawPassword.trim().toLowerCase())) {
            throw new IllegalStateException("Bootstrap admin failure: forbidden sample/default password.");
        }

        String normalizedEmail = email.trim().toLowerCase();
        var existing = staffUserRepository.findByEmailIgnoreCase(normalizedEmail);
        if (existing.isPresent()) {
            log.info("Bootstrap SUPERADMIN '{}' already exists; skipping provisioning.", normalizedEmail);
            return existing.get();
        }

        StaffUser admin = StaffUser.builder()
                .email(normalizedEmail)
                .passwordHash(passwordEncoder.encode(rawPassword))
                .displayName(displayName.trim())
                .role(StaffRole.SUPERADMIN)
                .status(StaffUserStatus.ACTIVE)
                .mfaEnabled(true)
                .mfaSecret(null)
                .pendingMfaSecret(encryptionService.encrypt(totpService.generateSecret()))
                .mustChangePassword(true)
                .build();

        StaffUser saved = staffUserRepository.save(admin);
        log.info("Provisioned bootstrap SUPERADMIN '{}' (ID: {}). First-login password rotation & MFA enrollment required.",
                normalizedEmail, saved.getId());
        return saved;
    }

    private String getOptionOrEnv(ApplicationArguments args, String optionName, String envName) {
        if (args != null && args.containsOption(optionName)) {
            List<String> values = args.getOptionValues(optionName);
            if (values != null && !values.isEmpty()) {
                return values.get(0);
            }
        }
        return environment.getProperty(envName);
    }
}
