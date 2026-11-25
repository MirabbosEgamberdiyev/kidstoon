package uz.kidstoon.common.security;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.util.Arrays;
import java.util.Set;

/**
 * OWASP ASVS Level 2 File Handling & Media Validation service.
 * Enforces magic number byte signatures, maximum size limits, and safe MIME types.
 */
@Slf4j
@Component
public class MediaFileValidator {

    public static final long MAX_IMAGE_BYTES = 20 * 1024 * 1024L;  // 20 MB
    public static final long MAX_AUDIO_BYTES = 50 * 1024 * 1024L;  // 50 MB
    public static final long MAX_VIDEO_BYTES = 500 * 1024 * 1024L; // 500 MB

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            "png", "jpg", "jpeg", "webp", "mp3", "wav", "mp4"
    );

    // Magic Numbers
    private static final byte[] PNG_MAGIC = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
    private static final byte[] JPEG_MAGIC = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] RIFF_MAGIC = new byte[]{0x52, 0x49, 0x46, 0x46}; // RIFF (WAV, WEBP)
    private static final byte[] MP3_ID3_MAGIC = new byte[]{0x49, 0x44, 0x33};     // ID3

    public void validateMedia(String filename, byte[] content, String expectedType) {
        if (filename == null || filename.isBlank()) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Filename cannot be empty");
        }

        if (content == null || content.length == 0) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Media content cannot be empty");
        }

        // 1. Extension check
        int dotIndex = filename.lastIndexOf('.');
        if (dotIndex == -1 || dotIndex == filename.length() - 1) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Filename must include a valid extension");
        }

        String extension = filename.substring(dotIndex + 1).toLowerCase();
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            log.warn("Blocked file with forbidden extension: {}", extension);
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Unsupported or dangerous file extension: " + extension);
        }

        // 2. Size limit checks
        long size = content.length;
        if ("IMAGE".equalsIgnoreCase(expectedType) && size > MAX_IMAGE_BYTES) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Image exceeds maximum allowed size of 20MB");
        }
        if ("AUDIO".equalsIgnoreCase(expectedType) && size > MAX_AUDIO_BYTES) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Audio exceeds maximum allowed size of 50MB");
        }
        if ("VIDEO".equalsIgnoreCase(expectedType) && size > MAX_VIDEO_BYTES) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Video exceeds maximum allowed size of 500MB");
        }

        // 3. Magic Number signature inspection
        validateMagicBytes(extension, content);
    }

    private void validateMagicBytes(String extension, byte[] data) {
        if (data.length < 8) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "File too small to be valid media");
        }

        switch (extension) {
            case "png":
                if (!matchesPrefix(data, PNG_MAGIC)) {
                    throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Corrupted or spoofed PNG: magic bytes mismatch");
                }
                break;
            case "jpg":
            case "jpeg":
                if (!matchesPrefix(data, JPEG_MAGIC)) {
                    throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Corrupted or spoofed JPEG: magic bytes mismatch");
                }
                break;
            case "webp":
            case "wav":
                if (!matchesPrefix(data, RIFF_MAGIC)) {
                    throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Corrupted or spoofed " + extension + ": missing RIFF header");
                }
                break;
            case "mp3":
                if (!matchesPrefix(data, MP3_ID3_MAGIC) && !(data[0] == (byte) 0xFF && (data[1] & 0xE0) == 0xE0)) {
                    throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Corrupted or spoofed MP3 audio signature");
                }
                break;
            case "mp4":
                // MP4 has ftyp box at offset 4..8
                if (data.length >= 12) {
                    byte[] ftyp = Arrays.copyOfRange(data, 4, 8);
                    String box = new String(ftyp);
                    if (!"ftyp".equals(box)) {
                        throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Corrupted or spoofed MP4 video header");
                    }
                }
                break;
        }
    }

    private boolean matchesPrefix(byte[] data, byte[] prefix) {
        if (data.length < prefix.length) return false;
        for (int i = 0; i < prefix.length; i++) {
            if (data[i] != prefix[i]) return false;
        }
        return true;
    }
}
