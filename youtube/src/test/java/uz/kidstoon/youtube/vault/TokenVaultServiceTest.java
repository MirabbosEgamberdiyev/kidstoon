package uz.kidstoon.youtube.vault;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.KidsToonException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TokenVaultServiceTest {

    private static final String SAMPLE_HEX_KEY = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String KEY_ID = "test-key-v1";

    private TokenVaultService tokenVaultService;

    @BeforeEach
    void setUp() {
        tokenVaultService = new TokenVaultService(SAMPLE_HEX_KEY, KEY_ID);
    }

    @Test
    @DisplayName("Should successfully encrypt and decrypt OAuth2 refresh token using AES-256-GCM")
    void shouldEncryptAndDecryptTokenRoundTrip() {
        String plainToken = "1//04abcDEF123456789_refresh_token_very_secret_kids_toon";

        TokenVaultService.EncryptedToken encrypted = tokenVaultService.encrypt(plainToken);

        assertThat(encrypted).isNotNull();
        assertThat(encrypted.getCipherTextBase64()).isNotEmpty();
        assertThat(encrypted.getIvHex()).hasSize(24); // 12 bytes IV = 24 hex characters
        assertThat(encrypted.getKeyId()).isEqualTo(KEY_ID);

        String decrypted = tokenVaultService.decrypt(encrypted);
        assertThat(decrypted).isEqualTo(plainToken);
    }

    @Test
    @DisplayName("Should produce different ciphertexts for the same plaintext due to random 96-bit IV")
    void shouldProduceDifferentCiphertextForSamePlaintext() {
        String plainToken = "my_super_secret_oauth_token";

        TokenVaultService.EncryptedToken enc1 = tokenVaultService.encrypt(plainToken);
        TokenVaultService.EncryptedToken enc2 = tokenVaultService.encrypt(plainToken);

        assertThat(enc1.getCipherTextBase64()).isNotEqualTo(enc2.getCipherTextBase64());
        assertThat(enc1.getIvHex()).isNotEqualTo(enc2.getIvHex());

        // Both decrypt back to same plaintext
        assertThat(tokenVaultService.decrypt(enc1)).isEqualTo(plainToken);
        assertThat(tokenVaultService.decrypt(enc2)).isEqualTo(plainToken);
    }

    @Test
    @DisplayName("Should detect ciphertext tampering and fail authentication tag validation")
    void shouldThrowWhenCiphertextIsTampered() {
        String plainToken = "confidential_token";
        TokenVaultService.EncryptedToken encrypted = tokenVaultService.encrypt(plainToken);

        // Tamper with ciphertext by corrupting bytes directly in the authentication tag
        byte[] rawCipher = java.util.Base64.getDecoder().decode(encrypted.getCipherTextBase64());
        rawCipher[0] = (byte) (rawCipher[0] ^ 0xFF);
        encrypted.setCipherTextBase64(java.util.Base64.getEncoder().encodeToString(rawCipher));

        assertThatThrownBy(() -> tokenVaultService.decrypt(encrypted))
                .isInstanceOf(KidsToonException.class);
    }

    @Test
    @DisplayName("Should throw IllegalArgumentException when encrypting null or empty token")
    void shouldThrowOnNullOrBlankToken() {
        assertThatThrownBy(() -> tokenVaultService.encrypt(null))
                .isInstanceOf(IllegalArgumentException.class);

        assertThatThrownBy(() -> tokenVaultService.encrypt("   "))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Should re-encrypt legacy token with new active primary key")
    void shouldReEncryptTokenWithNewKey() {
        String legacyKeyId = "legacy-key-v0";
        String legacyHexKey = "fedcba9876543210fedcba9876543210fedcba9876543210fedcba9876543210";
        TokenVaultService legacyVault = new TokenVaultService(legacyHexKey, legacyKeyId);

        String token = "ya29.sample_oauth_token_to_rotate";
        TokenVaultService.EncryptedToken oldEncrypted = legacyVault.encrypt(token);

        TokenVaultService newVault = new TokenVaultService(
                SAMPLE_HEX_KEY,
                KEY_ID,
                legacyKeyId + ":" + legacyHexKey
        );

        TokenVaultService.EncryptedToken rotated = newVault.reEncrypt(
                oldEncrypted.getCipherTextBase64(),
                oldEncrypted.getIvHex(),
                oldEncrypted.getKeyId()
        );

        assertThat(rotated.getKeyId()).isEqualTo(KEY_ID);
        assertThat(newVault.decrypt(rotated)).isEqualTo(token);
    }
}
