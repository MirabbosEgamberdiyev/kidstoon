package uz.kidstoon.common.util;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public final class HashUtils {

    private HashUtils() {}

    public static String sha256(String input) {
        if (input == null) {
            return "";
        }
        return sha256(input.getBytes(StandardCharsets.UTF_8));
    }

    public static String sha256(byte[] bytes) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(bytes);
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 algorithm not available", e);
        }
    }

    public static String computeInputHash(Object... components) {
        StringBuilder sb = new StringBuilder();
        for (Object component : components) {
            if (component != null) {
                sb.append(component.toString()).append("::");
            }
        }
        return sha256(sb.toString());
    }
}
