package uz.kidstoon.config;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.test.util.ReflectionTestUtils;
import uz.kidstoon.api.security.JwtProperties;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class StartupSecretsValidatorTest {

    @Configuration
    @EnableConfigurationProperties(JwtProperties.class)
    static class JwtPropsTestConfig {
    }

    @Test
    @DisplayName("P0-2: Spring ConfigurationProperties fails startup when kidstoon.security.jwt-secret is blank or < 32 chars")
    void springBootContextMustFailWhenJwtSecretMissingOrShort() {
        new ApplicationContextRunner()
                .withUserConfiguration(JwtPropsTestConfig.class)
                .withPropertyValues(
                        "kidstoon.security.jwt-secret=short",
                        "kidstoon.security.token-encryption-key=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef"
                )
                .run(ctx -> assertThat(ctx).hasFailed());

        new ApplicationContextRunner()
                .withUserConfiguration(JwtPropsTestConfig.class)
                .withPropertyValues(
                        "kidstoon.security.jwt-secret=ValidLongSecretKeyOver32CharsForTestVerification2026!",
                        "kidstoon.security.token-encryption-key=0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                        "kidstoon.security.jwt-access-expiration-minutes=15"
                )
                .run(ctx -> {
                    assertThat(ctx).hasNotFailed();
                    assertThat(ctx).hasSingleBean(JwtProperties.class);
                });
    }

    @Test
    @DisplayName("P0-6: application.yml must NOT default spring.profiles.active to local")
    void applicationYmlMustNotDefaultToLocalProfile() throws Exception {
        String yaml = Files.readString(Path.of("src/main/resources/application.yml"));
        assertThat(yaml).doesNotContain("${SPRING_PROFILES_ACTIVE:local}");
    }

    @Test
    @DisplayName("StartupSecretsValidator must reject missing or default payment, OAuth, telegram, and vault secrets in prod")
    void shouldFailOnMissingIntegrationSecretsInProd() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        StartupSecretsValidator validator = new StartupSecretsValidator(env);
        ReflectionTestUtils.setField(validator, "jwtSecret", "ProdSuperLongRandomJwtSecretKeyMinimum32Chars_991122!");
        ReflectionTestUtils.setField(validator, "tokenEncryptionKey", "f1e2d3c4b5a69788796a5b4c3d2e1f00112233445566778899aabbccddeeff00");
        ReflectionTestUtils.setField(validator, "datasourcePassword", "ProdDbPassword_Strong!123");
        ReflectionTestUtils.setField(validator, "rabbitmqPassword", "ProdRabbitPassword_Strong!123");
        ReflectionTestUtils.setField(validator, "storageAccessKey", "prod_minio_access_key");
        ReflectionTestUtils.setField(validator, "storageSecretKey", "ProdStorageSecretKey_Strong!123");
        // Payment, OAuth, Telegram left missing/default -> MUST throw IllegalStateException!
        ReflectionTestUtils.setField(validator, "paymeSecretKey", "payme_test_secret_key");
        ReflectionTestUtils.setField(validator, "clickSecretKey", "");
        ReflectionTestUtils.setField(validator, "stripeWebhookSecret", "whsec_mock");
        ReflectionTestUtils.setField(validator, "googleClientSecret", "");
        ReflectionTestUtils.setField(validator, "telegramWebhookSecret", "");

        assertThatThrownBy(validator::validateSecretsOnStartup)
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("StartupSecretsValidator passes in prod when all required secrets are genuinely populated")
    void shouldPassWhenAllProdSecretsConfigured() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        StartupSecretsValidator validator = new StartupSecretsValidator(env);
        ReflectionTestUtils.setField(validator, "jwtSecret", "ProdSuperLongRandomJwtSecretKeyMinimum32Chars_991122!");
        ReflectionTestUtils.setField(validator, "tokenEncryptionKey", "f1e2d3c4b5a69788796a5b4c3d2e1f00112233445566778899aabbccddeeff00");
        ReflectionTestUtils.setField(validator, "datasourcePassword", "ProdDbPassword_Strong!123");
        ReflectionTestUtils.setField(validator, "rabbitmqPassword", "ProdRabbitPassword_Strong!123");
        ReflectionTestUtils.setField(validator, "storageAccessKey", "prod_minio_access_key");
        ReflectionTestUtils.setField(validator, "storageSecretKey", "ProdStorageSecretKey_Strong!123");
        ReflectionTestUtils.setField(validator, "paymeMerchantId", "prod_payme_merchant_8821");
        ReflectionTestUtils.setField(validator, "paymeSecretKey", "ProdPaymeSecretKey_99887766!");
        ReflectionTestUtils.setField(validator, "clickServiceId", "prod_click_service_123");
        ReflectionTestUtils.setField(validator, "clickMerchantId", "prod_click_merchant_456");
        ReflectionTestUtils.setField(validator, "clickSecretKey", "ProdClickSecretKey_11223344!");
        ReflectionTestUtils.setField(validator, "stripeApiKey", "sk_live_prod_real_stripe_key_123456");
        ReflectionTestUtils.setField(validator, "stripeWebhookSecret", "whsec_prod_real_webhook_secret_123456");
        ReflectionTestUtils.setField(validator, "googleClientId", "prod-client-id.apps.googleusercontent.com");
        ReflectionTestUtils.setField(validator, "googleClientSecret", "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6");
        ReflectionTestUtils.setField(validator, "telegramWebhookSecret", "ProdTelegramWebhookSecretToken_123456");
        ReflectionTestUtils.setField(validator, "telegramBotToken", "123456789:ProdBotTokenSecretValueXYZ");
        ReflectionTestUtils.setField(validator, "telegramEnabled", true);

        validator.validateSecretsOnStartup();
    }

    @Test
    @DisplayName("StartupSecretsValidator rejects disabled staff MFA outside local/test profiles")
    void shouldRejectDisabledStaffMfaInProd() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");

        StartupSecretsValidator validator = new StartupSecretsValidator(env);
        ReflectionTestUtils.setField(validator, "staffMfaRequired", false);

        assertThatThrownBy(validator::validateSecretsOnStartup)
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("staff-mfa-required");
    }
}
