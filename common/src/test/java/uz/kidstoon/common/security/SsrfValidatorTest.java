package uz.kidstoon.common.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.error.KidsToonException;

import java.net.InetAddress;
import java.net.UnknownHostException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SsrfValidatorTest {

    private final SsrfValidator validator = new SsrfValidator();

    @Test
    @DisplayName("Blocks localhost, loopback and cloud metadata endpoints")
    void testBlockedMetadataAndLocalhost() {
        assertThatThrownBy(() -> validator.validateSafeUrl("http://localhost:8080/admin"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Forbidden host target: localhost");

        assertThatThrownBy(() -> validator.validateSafeUrl("http://127.0.0.1:8080/secrets"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("protected private IP address: 127.0.0.1");

        assertThatThrownBy(() -> validator.validateSafeUrl("http://169.254.169.254/latest/meta-data/"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Forbidden host target: 169.254.169.254");
    }

    @Test
    @DisplayName("Blocks non-HTTP schemes such as file:// and gopher://")
    void testBlockedSchemes() {
        assertThatThrownBy(() -> validator.validateSafeUrl("file:///etc/passwd"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Forbidden URL scheme: file");

        assertThatThrownBy(() -> validator.validateSafeUrl("gopher://evil.com/"))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Forbidden URL scheme: gopher");
    }

    @Test
    @DisplayName("Detects private IP addresses across RFC 1918 ranges")
    void testIsPrivateOrLocalAddress() throws UnknownHostException {
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("10.0.0.1"))).isTrue();
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("172.16.5.20"))).isTrue();
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("172.31.255.255"))).isTrue();
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("192.168.1.1"))).isTrue();
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("169.254.1.1"))).isTrue();
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("127.0.0.1"))).isTrue();

        // Public IPs
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("8.8.8.8"))).isFalse();
        assertThat(validator.isPrivateOrLocalAddress(InetAddress.getByName("1.1.1.1"))).isFalse();
    }
}
