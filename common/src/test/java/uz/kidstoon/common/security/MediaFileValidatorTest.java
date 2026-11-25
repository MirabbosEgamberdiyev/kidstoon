package uz.kidstoon.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.KidsToonException;

import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MediaFileValidatorTest {

    private final MediaFileValidator validator = new MediaFileValidator();

    @Test
    @DisplayName("Validates authentic PNG file by magic bytes")
    void testValidPng() {
        byte[] validPng = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };

        assertThatNoException().isThrownBy(() ->
                validator.validateMedia("character_frame.png", validPng, "IMAGE")
        );
    }

    @Test
    @DisplayName("Rejects spoofed PNG file with text content")
    void testSpoofedPng() {
        byte[] spoofed = "<?php echo 'malicious script'; ?>".getBytes();

        assertThatThrownBy(() -> validator.validateMedia("payload.png", spoofed, "IMAGE"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("magic bytes mismatch");
    }

    @Test
    @DisplayName("Rejects dangerous executable extensions")
    void testDangerousExtension() {
        byte[] dummy = new byte[100];

        assertThatThrownBy(() -> validator.validateMedia("shell.sh", dummy, "IMAGE"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Unsupported or dangerous file extension");
    }

    @Test
    @DisplayName("Enforces maximum size threshold")
    void testSizeLimit() {
        byte[] validPngHeader = new byte[]{
                (byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
                0x00, 0x00, 0x00, 0x0D, 0x49, 0x48, 0x44, 0x52
        };
        // 25 MB payload
        byte[] oversized = new byte[25 * 1024 * 1024];
        System.arraycopy(validPngHeader, 0, oversized, 0, validPngHeader.length);

        assertThatThrownBy(() -> validator.validateMedia("huge.png", oversized, "IMAGE"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("maximum allowed size");
    }
}
