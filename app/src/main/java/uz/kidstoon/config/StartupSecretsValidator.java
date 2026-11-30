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
 * Validates on application startup that mandatory security credentials and integration secrets are present,
 * properly configured, and do NOT match insecure default or sample values.
 * Fails fast with IllegalStateException in non-local/non-test environments.
 */
@Slf4j
@Component
public class StartupSecretsValidator {

    private static final Set<String> INSECURE_SAMPLE_VALUES = Set.of(
            "KidsToonStudioSuperSecretKeyForJwtTokenSigningMustBeAtLeast256BitsLong!",
            "super_secret_jwt_signing_key_kidstoon_2026_minimum_32_chars!",
            "local_dev_jwt_secret_signing_key_kidstoon_min_32_characters_long!",
            "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
            "KidsToonStudioAES256MasterKey2026Secure!",
            "kidstoon_secret_password",
            "kidstoon_local_dev_password",
            "kidstoon_rabbit_password",
            "kidstoon_local_rabbit_password",
            "minioadmin_secret",
            "minio_local_dev_secret",
            "minio_local_dev_key",
            "minioadmin",
            "payme_test_merchant_id",
            "payme_test_secret_key",
            "click_test_service_id",
            "click_test_merchant_id",
            "click_test_secret_key",
            "sk_test_mock",
            "whsec_mock",
            "mock-bot-token",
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

    @Value("${kidstoon.storage.access-key:}")
    private String storageAccessKey;

    @Value("${kidstoon.storage.secret-key:}")
    private String storageSecretKey;

    @Value("${kidstoon.payment.payme.merchant-id:}")
    private String paymeMerchantId;

    @Value("${kidstoon.payment.payme.secret-key:}")
    private String paymeSecretKey;

    @Value("${kidstoon.payment.click.service-id:}")
    private String clickServiceId;

    @Value("${kidstoon.payment.click.merchant-id:}")
    private String clickMerchantId;

    @Value("${kidstoon.payment.click.secret-key:}")
    private String clickSecretKey;

    @Value("${kidstoon.payment.stripe.api-key:}")
    private String stripeApiKey;

    @Value("${kidstoon.payment.stripe.webhook-secret:}")
    private String stripeWebhookSecret;

    @Value("${kidstoon.youtube.client-id:}")
    private String googleClientId;

    @Value("${kidstoon.youtube.client-secret:}")
    private String googleClientSecret;

    @Value("${kidstoon.telegram.webhook-secret:}")
    private String telegramWebhookSecret;

    @Value("${kidstoon.telegram.bot-token:}")
    private String telegramBotToken;

    @Value("${kidstoon.security.staff-mfa-required:true}")
    private boolean staffMfaRequired = true;

    @Value("${kidstoon.app.public-base-url:}")
    private String publicBaseUrl;

    @Value("${kidstoon.telegram.enabled:false}")
    private boolean telegramEnabled;

    public StartupSecretsValidator(Environment environment) {
        this.environment = environment;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void validateSecretsOnStartup() {
        List<String> activeProfiles = Arrays.asList(environment.getActiveProfiles());
        boolean isLocal = activeProfiles.contains("local") || activeProfiles.contains("test");
        boolean isRenderOnly = activeProfiles.contains("render");

        log.info("Executing startup secrets validation (active profiles: {}, isLocal: {}, isRenderOnly: {})",
                activeProfiles, isLocal, isRenderOnly);

        if (activeProfiles.isEmpty()) {
            throw new IllegalStateException("Startup validation failure: No active Spring profile set. Explicitly set SPRING_PROFILES_ACTIVE.");
        }

        if (!isLocal) {
            if (!staffMfaRequired) {
                throw new IllegalStateException("Startup check failed: kidstoon.security.staff-mfa-required=false is only allowed in local/test profiles.");
            }
            validateSecret("kidstoon.security.jwt-secret", jwtSecret, 32);
            validateSecret("kidstoon.security.token-encryption-key", tokenEncryptionKey, 32);
            validatePublicBaseUrl();
            validateSecret("spring.datasource.password", datasourcePassword, 8);
            validateSecret("spring.rabbitmq.password", rabbitmqPassword, 8);
            validateSecret("kidstoon.storage.access-key", storageAccessKey, 4);
            validateSecret("kidstoon.storage.secret-key", storageSecretKey, 8);

            if (!isRenderOnly) {
                validateSecret("kidstoon.payment.payme.merchant-id", paymeMerchantId, 4);
                validateSecret("kidstoon.payment.payme.secret-key", paymeSecretKey, 8);
                validateSecret("kidstoon.payment.click.service-id", clickServiceId, 2);
                validateSecret("kidstoon.payment.click.merchant-id", clickMerchantId, 2);
                validateSecret("kidstoon.payment.click.secret-key", clickSecretKey, 8);
                validateSecret("kidstoon.payment.stripe.api-key", stripeApiKey, 8);
                validateSecret("kidstoon.payment.stripe.webhook-secret", stripeWebhookSecret, 8);
                validateSecret("kidstoon.youtube.client-id", googleClientId, 8);
                validateSecret("kidstoon.youtube.client-secret", googleClientSecret, 8);
                validateSecret("kidstoon.telegram.webhook-secret", telegramWebhookSecret, 16);
                if (telegramEnabled) {
                    validateSecret("kidstoon.telegram.bot-token", telegramBotToken, 16);
                }
            }
        } else {
            if (jwtSecret == null || jwtSecret.isBlank() || jwtSecret.length() < 32) {
                throw new IllegalStateException("Startup check failed: kidstoon.security.jwt-secret must be at least 32 characters even in local profile.");
            }
            if (tokenEncryptionKey == null || tokenEncryptionKey.isBlank()) {
                throw new IllegalStateException("Startup check failed: kidstoon.security.token-encryption-key must not be empty even in local profile.");
            }
            log.info("Local/test profile detected. Development credentials permitted ONLY in local/test profile.");
        }

        log.info("Startup secrets validation passed successfully.");
    }

    /** Links in password-reset / verification emails must point at the real public origin, never localhost. */
    private void validatePublicBaseUrl() {
        if (publicBaseUrl == null) {
            return;
        }
        String normalized = publicBaseUrl.trim().toLowerCase();
        if (normalized.isEmpty()
                || !(normalized.startsWith("https://") || normalized.startsWith("http://"))
                || normalized.contains("localhost")
                || normalized.contains("127.0.0.1")
                || normalized.contains("[::1]")) {
            throw new IllegalStateException(
                    "Startup validation failure: 'kidstoon.app.public-base-url' (KIDSTOON_PUBLIC_BASE_URL) must be a non-localhost http(s) origin outside local/test profiles.");
        }
    }

    private void validateSecret(String name, String value, int minLength) {
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalStateException(String.format(
                    "Startup validation failure: Required secret '%s' is missing or empty. Set via environment variable.", name
            ));
        }

        if (value.trim().length() < minLength) {
            throw new IllegalStateException(String.format(
                    "Startup validation failure: Secret '%s' length is %d, which is below minimum required length %d.",
                    name, value.trim().length(), minLength
            ));
        }

        String normalized = value.trim().toLowerCase();
        for (String sample : INSECURE_SAMPLE_VALUES) {
            if (normalized.equals(sample.toLowerCase())
                    || normalized.contains("change_me")
                    || normalized.contains("sample")
                    || normalized.contains("whsec_mock")
                    || normalized.contains("sk_test_mock")) {
                throw new IllegalStateException(String.format(
                        "Startup validation failure: Secret '%s' contains a prohibited insecure sample/default value.",
                        name
                ));
            }
        }
    }
}
