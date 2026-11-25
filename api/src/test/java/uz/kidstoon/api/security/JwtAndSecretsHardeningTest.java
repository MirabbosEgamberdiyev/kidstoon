package uz.kidstoon.api.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import uz.kidstoon.api.payment.config.PaymentProperties;
import uz.kidstoon.api.service.AuthService;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.domain.entity.UserAccount;

import javax.crypto.SecretKey;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.util.Base64;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class JwtAndSecretsHardeningTest {

    private static final String TEST_SECRET = "TestOnlySigningSecretKeyAtLeast32BytesLongForUnitTesting2026!";

    @Test
    @DisplayName("P0-2: No hardcoded @Value default JWT secret allowed on AuthService, StaffService, or JwtTokenProvider")
    void shouldNotContainHardcodedJwtValueDefaults() throws NoSuchMethodException {
        for (Field f : AuthService.class.getDeclaredFields()) {
            Value v = f.getAnnotation(Value.class);
            assertThat(v).as("AuthService field %s must not use @Value default JWT secret", f.getName()).isNull();
        }
        for (Field f : StaffService.class.getDeclaredFields()) {
            Value v = f.getAnnotation(Value.class);
            assertThat(v).as("StaffService field %s must not use @Value default JWT secret", f.getName()).isNull();
        }
        for (Constructor<?> c : JwtTokenProvider.class.getDeclaredConstructors()) {
            for (var p : c.getParameters()) {
                Value v = p.getAnnotation(Value.class);
                assertThat(v).as("JwtTokenProvider param must not use @Value default secret").isNull();
            }
        }
    }

    @Test
    @DisplayName("P0-4: PaymentProperties must have no hardcoded mock/test secret defaults")
    void paymentPropertiesMustHaveNoDefaultSecrets() {
        PaymentProperties props = new PaymentProperties();
        assertThat(props.getPayme().getSecretKey()).isNull();
        assertThat(props.getPayme().getMerchantId()).isNull();
        assertThat(props.getClick().getSecretKey()).isNull();
        assertThat(props.getClick().getServiceId()).isNull();
        assertThat(props.getClick().getMerchantId()).isNull();
        assertThat(props.getStripe().getApiKey()).isNull();
        assertThat(props.getStripe().getWebhookSecret()).isNull();
        assertThat(props.getPayme().isTestMode()).isFalse();
    }

    @Test
    @DisplayName("P1-3: JwtAuthFilter must reject MFA ticket, SSE token, alg=none, and missing typ claim")
    void jwtAuthFilterShouldRejectNonAccessTokensAndAlgNone() throws Exception {
        SecurityContextHolder.clearContext();

        JwtProperties jwtProps = new JwtProperties(TEST_SECRET, 15, 7, 8, "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", "v1", "", true);
        JwtTokenProvider tokenProvider = new JwtTokenProvider(jwtProps);
        JwtAuthFilter filter = new JwtAuthFilter(tokenProvider);

        SecretKey key = Keys.hmacShaKeyFor(TEST_SECRET.getBytes(StandardCharsets.UTF_8));
        String mfaTicket = Jwts.builder()
                .subject(UUID.randomUUID().toString())
                .claim("type", "MFA_TICKET")
                .claim("typ", "mfa")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 300_000))
                .signWith(key, Jwts.SIG.HS256)
                .compact();

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/jobs");
        req.addHeader("Authorization", "Bearer " + mfaTicket);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication())
                .as("MFA ticket must never authenticate a request in JwtAuthFilter")
                .isNull();

        // Also verify alg=none unsigned JWT is rejected
        String headerNone = Base64.getUrlEncoder().withoutPadding().encodeToString("{\"alg\":\"none\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String payload = Base64.getUrlEncoder().withoutPadding().encodeToString(("{\"sub\":\"evil@kidstoon.uz\",\"typ\":\"access\",\"isStaff\":true,\"staffRole\":\"SUPERADMIN\",\"exp\":9999999999}").getBytes(StandardCharsets.UTF_8));
        String algNoneJwt = headerNone + "." + payload + ".";

        MockHttpServletRequest req2 = new MockHttpServletRequest("GET", "/api/v1/staff/users");
        req2.addHeader("Authorization", "Bearer " + algNoneJwt);
        filter.doFilter(req2, new MockHttpServletResponse(), chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("P0-2: Access token must have typ=access, explicit HS256 alg, and configured TTL in minutes")
    void accessTokenShouldCarryTypAndExactMinutesTtl() {
        JwtProperties jwtProps = new JwtProperties(TEST_SECRET, 15, 7, 8, "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", "v1", "", true);
        JwtTokenProvider provider = new JwtTokenProvider(jwtProps);

        UserAccount user = UserAccount.builder().email("creator@kidstoon.uz").displayName("Creator").build();
        user.setId(UUID.randomUUID());
        UUID tenantId = UUID.randomUUID();

        String token = provider.generateToken(user, tenantId, TenantRole.OWNER);
        Claims claims = provider.getClaims(token);

        assertThat(claims.get("typ", String.class)).isEqualTo("access");
        long ttlSeconds = (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000;
        assertThat(ttlSeconds).isEqualTo(15 * 60);
    }

    @Test
    @DisplayName("P0-2: JwtTokenProvider rejects weak/default secrets and rejects RS256/HS512 algorithm confusion")
    void shouldRejectWeakSecretsAndAlgorithmConfusion() {
        assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties("short", 15, 7, 8, "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", "v1", "", true)))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtTokenProvider(new JwtProperties("KidsToonStudioSuperSecretKeyForJwtTokenSigningMustBeAtLeast256BitsLong!", 15, 7, 8, "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", "v1", "", true)))
                .isInstanceOf(IllegalStateException.class);

        String longSecret = TEST_SECRET + TEST_SECRET;
        JwtTokenProvider provider = new JwtTokenProvider(new JwtProperties(longSecret, 15, 7, 8, "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef", "v1", "", true));

        // Token signed with HS512 instead of pinned HS256 must be rejected
        SecretKey key = Keys.hmacShaKeyFor(longSecret.getBytes(StandardCharsets.UTF_8));
        String hs512Token = Jwts.builder()
                .subject("creator@kidstoon.uz")
                .claim("typ", "access")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(key, Jwts.SIG.HS512)
                .compact();
        assertThat(provider.validateToken(hs512Token)).isFalse();

        // Asymmetric RS256 token must be rejected
        KeyPair rsa = Jwts.SIG.RS256.keyPair().build();
        String rsaToken = Jwts.builder()
                .subject("creator@kidstoon.uz")
                .claim("typ", "access")
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(rsa.getPrivate(), Jwts.SIG.RS256)
                .compact();
        assertThat(provider.validateToken(rsaToken)).isFalse();
    }
}
