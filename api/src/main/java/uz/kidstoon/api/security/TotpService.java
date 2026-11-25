package uz.kidstoon.api.security;

import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

/**
 * Production RFC 6238 Time-Based One-Time Password (TOTP) and Recovery Code Service.
 */
@Service
public class TotpService {

    private static final int TIME_STEP_SECONDS = 30;
    private static final int DIGITS = 6;
    private static final int MODULUS = 1_000_000;
    private static final String HMAC_ALGO = "HmacSHA1";
    private static final String BASE32_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
    private static final SecureRandom RANDOM = new SecureRandom();

    /**
     * Generates a new 160-bit (20 bytes) Base32 secret key.
     */
    public String generateSecret() {
        byte[] buffer = new byte[20];
        RANDOM.nextBytes(buffer);
        return encodeBase32(buffer);
    }

    /**
     * Generates 10 secure random recovery codes.
     */
    public List<String> generateRecoveryCodes() {
        List<String> codes = new ArrayList<>(10);
        for (int i = 0; i < 10; i++) {
            StringBuilder sb = new StringBuilder();
            for (int j = 0; j < 8; j++) {
                sb.append(BASE32_CHARS.charAt(RANDOM.nextInt(BASE32_CHARS.length())));
                if (j == 3) {
                    sb.append('-');
                }
            }
            codes.add(sb.toString());
        }
        return codes;
    }

    /**
     * Builds standard otpauth:// URL for Google Authenticator / Authy QR code display.
     */
    public String getQrCodeUri(String secret, String accountName) {
        String issuer = "KidsToon Studio";
        return String.format("otpauth://totp/%s:%s?secret=%s&issuer=%s&algorithm=SHA1&digits=6&period=30",
                issuer.replace(" ", "%20"),
                accountName,
                secret,
                issuer.replace(" ", "%20"));
    }

    /**
     * Verifies a 6-digit TOTP code against a Base32 secret allowing +/- 1 time step drift.
     */
    public boolean verifyCode(String secret, String code) {
        return verifyCodeAndGetStep(secret, code, null).isPresent();
    }

    /**
     * Verifies a 6-digit TOTP code and enforces replay protection against {@code lastUsedStep}.
     *
     * @return the matched time-step index if valid and strictly newer than {@code lastUsedStep}
     */
    public java.util.OptionalLong verifyCodeAndGetStep(String secret, String code, Long lastUsedStep) {
        if (secret == null || secret.isBlank() || code == null) {
            return java.util.OptionalLong.empty();
        }
        String trimmed = code.trim();
        if (trimmed.length() != DIGITS || !trimmed.chars().allMatch(Character::isDigit)) {
            return java.util.OptionalLong.empty();
        }

        try {
            int inputCode = Integer.parseInt(trimmed);
            long currentWindow = Instant.now().getEpochSecond() / TIME_STEP_SECONDS;
            byte[] keyBytes = decodeBase32(secret.trim().toUpperCase());

            // Check previous, current, and next window
            for (int i = -1; i <= 1; i++) {
                long step = currentWindow + i;
                int calculated = calculateCode(keyBytes, step);
                if (calculated == inputCode) {
                    if (lastUsedStep != null && step <= lastUsedStep) {
                        return java.util.OptionalLong.empty();
                    }
                    return java.util.OptionalLong.of(step);
                }
            }
        } catch (Exception e) {
            return java.util.OptionalLong.empty();
        }
        return java.util.OptionalLong.empty();
    }

    private int calculateCode(byte[] key, long timeWindow) throws GeneralSecurityException {
        byte[] data = ByteBuffer.allocate(8).putLong(timeWindow).array();
        Mac mac = Mac.getInstance(HMAC_ALGO);
        mac.init(new SecretKeySpec(key, HMAC_ALGO));
        byte[] hash = mac.doFinal(data);

        int offset = hash[hash.length - 1] & 0x0F;
        int binary = ((hash[offset] & 0x7F) << 24)
                | ((hash[offset + 1] & 0xFF) << 16)
                | ((hash[offset + 2] & 0xFF) << 8)
                | (hash[offset + 3] & 0xFF);

        return binary % MODULUS;
    }

    private static String encodeBase32(byte[] data) {
        StringBuilder result = new StringBuilder((data.length * 8 + 4) / 5);
        int buffer = 0;
        int next = 0;
        int bitsLeft = 0;

        while (next < data.length) {
            buffer <<= 8;
            buffer |= (data[next++] & 0xFF);
            bitsLeft += 8;
            while (bitsLeft >= 5) {
                bitsLeft -= 5;
                int index = (buffer >> bitsLeft) & 0x1F;
                result.append(BASE32_CHARS.charAt(index));
            }
        }

        if (bitsLeft > 0) {
            int index = (buffer << (5 - bitsLeft)) & 0x1F;
            result.append(BASE32_CHARS.charAt(index));
        }

        return result.toString();
    }

    private static byte[] decodeBase32(String base32) {
        String clean = base32.replaceAll("[^A-Z2-7]", "");
        byte[] bytes = new byte[clean.length() * 5 / 8];
        int buffer = 0;
        int bitsLeft = 0;
        int count = 0;

        for (int i = 0; i < clean.length(); i++) {
            char c = clean.charAt(i);
            int val = BASE32_CHARS.indexOf(c);
            if (val < 0) continue;

            buffer <<= 5;
            buffer |= val;
            bitsLeft += 5;

            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                bytes[count++] = (byte) ((buffer >> bitsLeft) & 0xFF);
            }
        }
        return bytes;
    }
}
