package uz.kidstoon.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;
import java.util.Set;

/**
 * Validates on application startup that mandatory security credentials and secrets are present,
 * properly configured, and do NOT match insecure default or sample values.
 * Fails fast with IllegalStateException if an insecure or missing secret is detected in production.
 */
@Slf4j
@Component
public class StartupSecretsValidator {

    private static final Set<String> INSECURE_SAMPLE_VALUES = Set.of(
            "super_secret_jwt_signing_key_kidstoon_2026_minimum_32_chars!",
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            "kidstoon_secret_password",
            "kidstoon_rabbit_password",
            "minioadmin_secret",
            "minioadmin",
            "password",
            "secret",
            "change_me",
            "changeme",
            "123456",
            "12345678"
    );

    private final Environment environment;

    @Value("${kidstoon.security.jwt-secret:}")
    private String jwtSecret;

    @Value("${kidstoon.security.token-encryption-key:}")
    private String tokenEncryptionKey;

    @Value("${spring.datasource.password:}")
    private String datasourcePassword;

    @Value("${spring.rabbitmq.password:}")
    private String rabbitmqPassword;

    @Value("${kidstoon.storage.secret-key:}")
    private String storageSecretKey;

    public StartupSecretsValidator(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void validateSecretsOnStartup() {
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        boolean isLocal = activeProfiles.contains("local") || activeProfiles.contains("test");

        log.info("Executing startup secrets validation (active profiles: {}, isLocal: {})", activeProfiles, isLocal);

        if (!isLocal) {
            // Strict enforcement for non-local profiles (staging, prod, kubernetes, docker)
            validateSecret("kidstoon.security.jwt-secret", jwtSecret, 32);
            validateSecret("kidstoon.security.token-encryption-key", tokenEncryptionKey, 32);
            validateSecret("spring.datasource.password", datasourcePassword, 8);
            validateSecret("spring.rabbitmq.password", rabbitmqPassword, 8);
            validateSecret("kidstoon.storage.secret-key", storageSecretKey, 8);
        } else {
            // Local development: warn if empty, reject empty JWT secret
            if (jwtSecret == null || jwtSecret.isBlank()) {
                throw new IllegalStateException("Startup check failed: kidstoon.security.jwt-secret must not be empty even in local profile.");
            }
            if (jwtSecret.length() < 32) {
                throw new IllegalStateException("Startup check failed: kidstoon.security.jwt-secret must be at least 32 characters long.");
            }
            log.info("Local environment detected. Sample development credentials permitted for local testing.");
        }

        log.info("Startup secrets validation passed successfully.");
    }

    private void validateSecret(String name, String value, int minLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(String.format(
                    "Startup validation failure: Required secret '%s' is missing or empty. Set via environment variable.", name
            ));
        }

        if (value.length() < minLength) {
            throw new IllegalStateException(String.format(
                    "Startup validation failure: Secret '%s' length is %d, which is below the minimum required length of %d.",
                    name, value.length(), minLength
            ));
        }

        String normalized = value.trim().toLowerCase();
        for (String sample : INSECURE_SAMPLE_VALUES) {
            if (normalized.equals(sample.toLowerCase()) || normalized.contains("change_me") || normalized.contains("sample")) {
                throw new IllegalStateException(String.format(
                        "Startup validation failure: Secret '%s' contains a prohibited insecure sample value. You must supply a genuine production secret.",
                        name
                ));
            }
        }
    }
}
