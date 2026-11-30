package uz.kidstoon.api.security;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class RateLimitingFilterClientIpTest {

    private final RateLimitingFilter filter = new RateLimitingFilter(mock(RateLimiterService.class));

    private MockHttpServletRequest req(String remote, String xff) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/api/v1/auth/login");
        r.setRemoteAddr(remote);
        if (xff != null) {
            r.addHeader("X-Forwarded-For", xff);
        }
        return r;
    }

    @Test
    @DisplayName("No XFF: direct peer is used")
    void noXff() {
        assertThat(filter.resolveClientIp(req("10.0.0.5", null))).isEqualTo("10.0.0.5");
        assertThat(filter.resolveClientIp(req("198.51.100.7", null))).isEqualTo("198.51.100.7");
    }

    @Test
    @DisplayName("Spoofed left-most entry is ignored; hop appended by trusted nginx wins")
    void spoofedLeftmost() {
        assertThat(filter.resolveClientIp(req("172.18.0.3", "1.2.3.4, 203.0.113.50"))).isEqualTo("203.0.113.50");
    }

    @Test
    @DisplayName("Chain through two trusted proxies returns first untrusted hop from the right")
    void twoTrustedProxies() {
        assertThat(filter.resolveClientIp(req("10.0.0.2", "6.6.6.6, 203.0.113.50, 10.1.1.1, 192.168.0.9")))
                .isEqualTo("203.0.113.50");
    }

    @Test
    @DisplayName("Untrusted direct peer: XFF is ignored")
    void untrustedPeer() {
        assertThat(filter.resolveClientIp(req("198.51.100.7", "203.0.113.99"))).isEqualTo("198.51.100.7");
    }

    @Test
    @DisplayName("All hops trusted or garbage: fall back to direct peer, never left-most")
    void fallbackToPeer() {
        assertThat(filter.resolveClientIp(req("10.0.0.2", "10.9.9.9, 192.168.1.1"))).isEqualTo("10.0.0.2");
        assertThat(filter.resolveClientIp(req("10.0.0.2", "1.2.3.4, not-an-ip"))).isEqualTo("10.0.0.2");
    }

    @Test
    @DisplayName("Configured CIDRs narrow trust; invalid CIDR fails fast")
    void configurableCidrs() {
        RateLimitingFilter narrow = new RateLimitingFilter(mock(RateLimiterService.class), "10.0.0.0/24");
        assertThat(narrow.resolveClientIp(req("10.0.1.2", "203.0.113.50"))).isEqualTo("10.0.1.2");
        assertThat(narrow.resolveClientIp(req("10.0.0.2", "203.0.113.50, 10.0.1.9"))).isEqualTo("10.0.1.9");
        assertThatThrownBy(() -> new RateLimitingFilter(mock(RateLimiterService.class), "bogus/8"))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
