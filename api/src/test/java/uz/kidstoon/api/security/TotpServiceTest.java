package uz.kidstoon.api.security;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class TotpServiceTest {

    private TotpService totpService;

    @BeforeEach
    void setUp() {
        totpService = new TotpService();
    }

    @Test
    @DisplayName("Should generate valid Base32 secret and 10 recovery codes")
    void shouldGenerateSecretAndRecoveryCodes() {
        String secret = totpService.generateSecret();
        assertThat(secret).isNotBlank().hasSize(32);

        List<String> codes = totpService.generateRecoveryCodes();
        assertThat(codes).hasSize(10);
        assertThat(codes.get(0)).matches("^[A-Z2-7]{4}-[A-Z2-7]{4}$");
    }

    @Test
    @DisplayName("Should construct standard otpauth URL for authenticator apps")
    void shouldConstructOtpauthUrl() {
        String secret = "JBSWY3DPEHPK3PXPJBSWY3DPEHPK3PXP";
        String uri = totpService.getQrCodeUri(secret, "creator@kidstoon.uz");

        assertThat(uri).startsWith("otpauth://totp/KidsToon%20Studio:creator@kidstoon.uz?secret=");
        assertThat(uri).contains("algorithm=SHA1&digits=6&period=30");
    }

    @Test
    @DisplayName("Should reject invalid or malformed codes")
    void shouldRejectInvalidCodes() {
        String secret = totpService.generateSecret();
        assertThat(totpService.verifyCode(secret, "123")).isFalse();
        assertThat(totpService.verifyCode(secret, "ABCDEF")).isFalse();
        assertThat(totpService.verifyCode(secret, null)).isFalse();
        assertThat(totpService.verifyCode(null, "123456")).isFalse();
    }
}
