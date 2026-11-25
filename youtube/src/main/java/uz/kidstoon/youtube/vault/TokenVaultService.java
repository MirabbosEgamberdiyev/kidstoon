package uz.kidstoon.youtube.vault;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.Map;

/**
 * Enterprise token vault providing AES-256-GCM authenticated encryption,
 * multi-key keyring management, and automated key rotation support.
 */
@Slf4j
@Service
public class TokenVaultService {

    private static final String AES_GCM_NO_PADDING = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12; // 96 bits for GCM
    private static final int GCM_TAG_LENGTH_BITS = 128;

    private final byte[] primaryKeyBytes;
    private final String primaryKeyId;
    private final Map<String, byte[]> keyRing = new HashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    public TokenVaultService(String hexKey, String keyId) {
        this(hexKey, keyId, null);
    }

    @org.springframework.beans.factory.annotation.Autowired
    public TokenVaultService(
            @Value("${kidstoon.security.token-encryption-key:0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef}") String hexKey,
            @Value("${kidstoon.security.token-encryption-key-id:primary-key-v1}") String keyId,
            @Value("${kidstoon.security.previous-token-encryption-keys:}") String previousKeysConfig
    ) {
        this.primaryKeyId = (keyId != null && !keyId.isBlank()) ? keyId : "primary-key-v1";
        this.primaryKeyBytes = parseKey(hexKey);
        this.keyRing.put(this.primaryKeyId, this.primaryKeyBytes);

        // Parse previous keys for seamless rotation: format "keyId1:hexKey1,keyId2:hexKey2"
        if (previousKeysConfig != null && !previousKeysConfig.isBlank()) {
            for (String pair : previousKeysConfig.split(",")) {
                String[] parts = pair.split(":");
                if (parts.length == 2 && !parts[0].isBlank() && !parts[1].isBlank()) {
                    try {
                        this.keyRing.put(parts[0].trim(), parseKey(parts[1].trim()));
                        log.info("Registered historical rotation key in vault ring: {}", parts[0].trim());
                    } catch (Exception e) {
                        log.warn("Failed to load historical key '{}' into vault ring: {}", parts[0], e.getMessage());
                    }
                }
            }
        }
    }

    private byte[] parseKey(String keyStr) {
        if (keyStr == null || keyStr.isBlank()) {
            byte[] key = new byte[32];
            new SecureRandom().nextBytes(key);
            return key;
        }
        try {
            if (keyStr.length() == 64) {
                return HexFormat.of().parseHex(keyStr);
            } else {
                byte[] raw = keyStr.getBytes(StandardCharsets.UTF_8);
                byte[] key = new byte[32];
                System.arraycopy(raw, 0, key, 0, Math.min(raw.length, 32));
                return key;
            }
        } catch (Exception e) {
            log.warn("Invalid hex key format, fallback to random key: {}", e.getMessage());
            byte[] key = new byte[32];
            new SecureRandom().nextBytes(key);
            return key;
        }
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class EncryptedToken {
        private String cipherTextBase64;
        private String ivHex;
        private String keyId;
    }

    /**
     * Current active encryption key ID.
     */
    public String getPrimaryKeyId() {
        return primaryKeyId;
    }

    /**
     * Encrypts plain-text token using AES-256-GCM under the primary active key.
     */
    public EncryptedToken encrypt(String plainToken) {
        if (plainToken == null || plainToken.isBlank()) {
            throw new IllegalArgumentException("Token to encrypt cannot be null or blank");
        }

        try {
            byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
            secureRandom.nextBytes(iv);

            SecretKey secretKey = new SecretKeySpec(primaryKeyBytes, "AES");
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);

            Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, parameterSpec);

            byte[] cipherText = cipher.doFinal(plainToken.getBytes(StandardCharsets.UTF_8));

            return EncryptedToken.builder()
                    .cipherTextBase64(Base64.getEncoder().encodeToString(cipherText))
                    .ivHex(HexFormat.of().formatHex(iv))
                    .keyId(primaryKeyId)
                    .build();

        } catch (Exception e) {
            log.error("Failed to encrypt OAuth token in vault", e);
            throw new KidsToonException(ErrorCode.INTERNAL_SERVER_ERROR, "Encryption failed in token vault", e);
        }
    }

    /**
     * Decrypts AES-256-GCM encrypted token.
     */
    public String decrypt(EncryptedToken token) {
        if (token == null) {
            throw new IllegalArgumentException("EncryptedToken cannot be null");
        }
        return decrypt(token.getCipherTextBase64(), token.getIvHex(), token.getKeyId());
    }

    /**
     * Decrypts AES-256-GCM encrypted token components using the matching key from the keyring.
     */
    public String decrypt(String cipherTextBase64, String ivHex, String keyId) {
        try {
            byte[] keyBytes = keyRing.getOrDefault(keyId, primaryKeyBytes);
            byte[] iv = HexFormat.of().parseHex(ivHex);
            byte[] cipherText = Base64.getDecoder().decode(cipherTextBase64);

            SecretKey secretKey = new SecretKeySpec(keyBytes, "AES");
            GCMParameterSpec parameterSpec = new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv);

            Cipher cipher = Cipher.getInstance(AES_GCM_NO_PADDING);
            cipher.init(Cipher.DECRYPT_MODE, secretKey, parameterSpec);

            byte[] plainTextBytes = cipher.doFinal(cipherText);
            return new String(plainTextBytes, StandardCharsets.UTF_8);

        } catch (Exception e) {
            log.error("Failed to decrypt OAuth token from vault (keyId: {})", keyId, e);
            throw new KidsToonException(ErrorCode.INTERNAL_SERVER_ERROR, "Failed to decrypt OAuth token", e);
        }
    }

    /**
     * Re-encrypts an existing encrypted token with the active primary key for key rotation.
     */
    public EncryptedToken reEncrypt(String cipherTextBase64, String ivHex, String oldKeyId) {
        String plainText = decrypt(cipherTextBase64, ivHex, oldKeyId);
        return encrypt(plainText);
    }

    /**
     * Masks token for safe logging (e.g. ya29.a0A...xyz).
     */
    public static String maskToken(String token) {
        if (token == null || token.length() <= 8) {
            return "********";
        }
        return token.substring(0, 6) + "..." + token.substring(token.length() - 4);
    }
}
