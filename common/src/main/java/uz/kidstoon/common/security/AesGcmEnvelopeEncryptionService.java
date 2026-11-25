package uz.kidstoon.common.security;

import lombok.extern.slf4j.Slf4j;

import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Production-ready AES-256-GCM Envelope Encryption Service with key versioning
 * and rotation support for OAuth tokens, API secrets, and sensitive credentials.
 */
@Slf4j
public class AesGcmEnvelopeEncryptionService implements EnvelopeEncryptionService {

    private static final String ENVELOPE_PREFIX = "enc";
    private static final String CIPHER_ALGORITHM = "AES/GCM/NoPadding";
    private static final String KEY_ALGORITHM = "AES";
    private static final int GCM_TAG_LENGTH_BITS = 128;
    private static final int GCM_IV_LENGTH_BYTES = 12;
    private static final int DEK_KEY_SIZE_BITS = 256;

    private final String activeKeyId;
    private final Map<String, SecretKey> kekStore = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    public AesGcmEnvelopeEncryptionService() {
        this("v1", System.getenv("KIDSTOON_MASTER_KEY"));
    }

    public AesGcmEnvelopeEncryptionService(String activeKeyId, String masterKeyBase64) {
        this.activeKeyId = activeKeyId != null ? activeKeyId : "v1";

        if (masterKeyBase64 != null && !masterKeyBase64.isBlank()) {
            byte[] keyBytes = Base64.getDecoder().decode(masterKeyBase64.trim());
            kekStore.put(this.activeKeyId, new SecretKeySpec(keyBytes, KEY_ALGORITHM));
        } else {
            // Default 256-bit fallback key for local dev / testing
            byte[] defaultKey = "KidsToonStudioAES256MasterKey2026Secure!".substring(0, 32).getBytes(StandardCharsets.UTF_8);
            kekStore.put(this.activeKeyId, new SecretKeySpec(defaultKey, KEY_ALGORITHM));
            log.info("Initialized EnvelopeEncryptionService with default development KEK ({})", this.activeKeyId);
        }
    }

    public void registerKey(String keyId, SecretKey key) {
        kekStore.put(keyId, key);
    }

    @Override
    public String encrypt(String plaintext) {
        if (plaintext == null || plaintext.isEmpty()) {
            return plaintext;
        }

        try {
            // 1. Generate ephemeral Data Encryption Key (DEK)
            KeyGenerator keyGen = KeyGenerator.getInstance(KEY_ALGORITHM);
            keyGen.init(DEK_KEY_SIZE_BITS, secureRandom);
            SecretKey dek = keyGen.generateKey();

            // 2. Encrypt plaintext with DEK using AES/GCM
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            Cipher dataCipher = Cipher.getInstance(CIPHER_ALGORITHM);
            dataCipher.init(Cipher.ENCRYPT_MODE, dek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));
            byte[] ciphertext = dataCipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            // 3. Encrypt (Wrap) DEK with active Key Encryption Key (KEK) using AES/GCM
            SecretKey kek = kekStore.get(activeKeyId);
            if (kek == null) {
                throw new IllegalStateException("Active KEK not found: " + activeKeyId);
            }

            byte[] kekIv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(kekIv);

            Cipher kekCipher = Cipher.getInstance(CIPHER_ALGORITHM);
            kekCipher.init(Cipher.ENCRYPT_MODE, kek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, kekIv));
            byte[] wrappedDek = kekCipher.doFinal(dek.getEncoded());

            // 4. Assemble envelope: enc:keyId:kekIv:wrappedDek:dataIv:ciphertext
            return String.join(":",
                    ENVELOPE_PREFIX,
                    activeKeyId,
                    Base64.getEncoder().encodeToString(kekIv),
                    Base64.getEncoder().encodeToString(wrappedDek),
                    Base64.getEncoder().encodeToString(iv),
                    Base64.getEncoder().encodeToString(ciphertext)
            );
        } catch (Exception e) {
            log.error("Failed to encrypt sensitive data via envelope encryption", e);
            throw new RuntimeException("Envelope encryption failed", e);
        }
    }

    @Override
    public String decrypt(String envelope) {
        if (envelope == null || !envelope.startsWith(ENVELOPE_PREFIX + ":")) {
            // Not encrypted or already plaintext
            return envelope;
        }

        try {
            String[] parts = envelope.split(":");
            if (parts.length != 6) {
                throw new IllegalArgumentException("Malformed cryptographic envelope format");
            }

            String keyId = parts[1];
            byte[] kekIv = Base64.getDecoder().decode(parts[2]);
            byte[] wrappedDek = Base64.getDecoder().decode(parts[3]);
            byte[] dataIv = Base64.getDecoder().decode(parts[4]);
            byte[] ciphertext = Base64.getDecoder().decode(parts[5]);

            SecretKey kek = kekStore.get(keyId);
            if (kek == null) {
                throw new IllegalStateException("Matching KEK not found for key version: " + keyId);
            }

            // 1. Unwrap DEK using KEK
            Cipher kekCipher = Cipher.getInstance(CIPHER_ALGORITHM);
            kekCipher.init(Cipher.DECRYPT_MODE, kek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, kekIv));
            byte[] dekBytes = kekCipher.doFinal(wrappedDek);
            SecretKey dek = new SecretKeySpec(dekBytes, KEY_ALGORITHM);

            // 2. Decrypt ciphertext using DEK
            Cipher dataCipher = Cipher.getInstance(CIPHER_ALGORITHM);
            dataCipher.init(Cipher.DECRYPT_MODE, dek, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, dataIv));
            byte[] decrypted = dataCipher.doFinal(ciphertext);

            return new String(decrypted, StandardCharsets.UTF_8);
        } catch (Exception e) {
            log.error("Failed to decrypt envelope data", e);
            throw new RuntimeException("Envelope decryption failed", e);
        }
    }

    @Override
    public boolean isRotatedKey(String envelope) {
        if (envelope == null || !envelope.startsWith(ENVELOPE_PREFIX + ":")) {
            return false;
        }
        String[] parts = envelope.split(":");
        return parts.length >= 2 && !activeKeyId.equals(parts[1]);
    }
}
