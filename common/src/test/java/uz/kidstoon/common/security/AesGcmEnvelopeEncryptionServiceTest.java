package uz.kidstoon.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AesGcmEnvelopeEncryptionServiceTest {

    private static String generateTestKeyBase64() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256);
        return Base64.getEncoder().encodeToString(keyGen.generateKey().getEncoded());
    }

    @Test
    @DisplayName("Envelope encryption rejects missing/null master key (fail-closed)")
    void testRejectsMissingMasterKey() {
        assertThatThrownBy(() -> new AesGcmEnvelopeEncryptionService("v1", null))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new AesGcmEnvelopeEncryptionService("v1", ""))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    @DisplayName("Envelope encryption encrypts and successfully decrypts sensitive text")
    void testEncryptAndDecrypt() throws Exception {
        AesGcmEnvelopeEncryptionService service = new AesGcmEnvelopeEncryptionService("v1", generateTestKeyBase64());

        String secretToken = "ya29.a0AfH6SMB_secret_google_oauth_refresh_token_123456789";
        String envelope = service.encrypt(secretToken);

        assertThat(envelope).startsWith("enc:v1:");
        assertThat(envelope).isNotEqualTo(secretToken);

        String decrypted = service.decrypt(envelope);
        assertThat(decrypted).isEqualTo(secretToken);
    }

    @Test
    @DisplayName("Plaintext or non-envelope strings pass through decrypt unchanged")
    void testPassThroughNonEncrypted() throws Exception {
        AesGcmEnvelopeEncryptionService service = new AesGcmEnvelopeEncryptionService("v1", generateTestKeyBase64());

        assertThat(service.decrypt("regular_plaintext")).isEqualTo("regular_plaintext");
        assertThat(service.decrypt(null)).isNull();
    }

    @Test
    @DisplayName("Key rotation supports multi-version decryption and marks rotated keys")
    void testKeyRotation() throws NoSuchAlgorithmException {
        KeyGenerator keyGen = KeyGenerator.getInstance("AES");
        keyGen.init(256);
        SecretKey keyV1 = keyGen.generateKey();
        SecretKey keyV2 = keyGen.generateKey();

        AesGcmEnvelopeEncryptionService serviceV1 = new AesGcmEnvelopeEncryptionService(
                "v1", Base64.getEncoder().encodeToString(keyV1.getEncoded()));

        String secret = "stripe_sk_live_very_secret_key_99999";
        String envelopeV1 = serviceV1.encrypt(secret);
        assertThat(envelopeV1).startsWith("enc:v1:");
        assertThat(serviceV1.isRotatedKey(envelopeV1)).isFalse();

        AesGcmEnvelopeEncryptionService serviceV2 = new AesGcmEnvelopeEncryptionService(
                "v2", Base64.getEncoder().encodeToString(keyV2.getEncoded()));
        serviceV2.registerKey("v1", keyV1);

        assertThat(serviceV2.decrypt(envelopeV1)).isEqualTo(secret);
        assertThat(serviceV2.isRotatedKey(envelopeV1)).isTrue();

        String envelopeV2 = serviceV2.encrypt(serviceV2.decrypt(envelopeV1));
        assertThat(envelopeV2).startsWith("enc:v2:");
        assertThat(serviceV2.isRotatedKey(envelopeV2)).isFalse();
        assertThat(serviceV2.decrypt(envelopeV2)).isEqualTo(secret);
    }
}
