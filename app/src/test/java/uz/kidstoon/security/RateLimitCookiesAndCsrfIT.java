package uz.kidstoon.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.api.security.TotpService;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.StaffUserStatus;
import uz.kidstoon.common.security.EnvelopeEncryptionService;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.StaffRefreshToken;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.repository.StaffRefreshTokenRepository;
import uz.kidstoon.domain.repository.StaffUserRepository;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RateLimitCookiesAndCsrfIT {

    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine");

    static {
        postgres.start();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
    }

    @MockBean
    private ConnectionFactory rabbitConnectionFactory;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private StaffUserRepository staffUserRepository;
    @Autowired private StaffRefreshTokenRepository staffRefreshTokenRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TotpService totpService;
    @Autowired private EnvelopeEncryptionService encryptionService;
    @Autowired private JwtTokenProvider jwtTokenProvider;

    private static String computeTotp(String base32Secret) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        String clean = base32Secret.trim().toUpperCase().replaceAll("[^A-Z2-7]", "");
        byte[] key = new byte[clean.length() * 5 / 8];
        int buffer = 0, bitsLeft = 0, idx = 0;
        for (int i = 0; i < clean.length(); i++) {
            buffer = (buffer << 5) | alphabet.indexOf(clean.charAt(i));
            bitsLeft += 5;
            if (bitsLeft >= 8) {
                bitsLeft -= 8;
                key[idx++] = (byte) ((buffer >> bitsLeft) & 0xFF);
            }
        }
        try {
            long step = Instant.now().getEpochSecond() / 30L;
            byte[] data = ByteBuffer.allocate(8).putLong(step).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0x0F;
            int bin = ((hash[offset] & 0x7F) << 24)
                    | ((hash[offset + 1] & 0xFF) << 16)
                    | ((hash[offset + 2] & 0xFF) << 8)
                    | (hash[offset + 3] & 0xFF);
            return String.format("%06d", bin % 1_000_000);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    @Test
    @DisplayName("P1-25: Auth endpoints (/signup, /mfa/verify, /refresh, /staff/auth/mfa, /staff/auth/refresh) are rate limited to 429")
    void authEndpointsAreRateLimited() throws Exception {
        String[][] endpoints = {
                {"/api/v1/auth/signup", "10.99.1.10", "{\"email\":\"bad\",\"password\":\"123\",\"displayName\":\"x\"}"},
                {"/api/v1/auth/mfa/verify", "10.99.1.11", "{\"mfaToken\":\"bad\",\"code\":\"000000\"}"},
                {"/api/v1/auth/refresh", "10.99.1.12", "{}"},
                {"/api/v1/staff/auth/mfa", "10.99.1.13", "{\"mfaToken\":\"bad\",\"code\":\"000000\"}"},
                {"/api/v1/staff/auth/refresh", "10.99.1.14", "{}"}
        };

        for (String[] ep : endpoints) {
            int lastStatus = 0;
            for (int i = 0; i < 12; i++) {
                MvcResult res = mockMvc.perform(post(ep[0])
                                .header("X-Forwarded-For", ep[1])
                                .header("Origin", "http://localhost:3000")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(ep[2]))
                        .andReturn();
                lastStatus = res.getResponse().getStatus();
                if (lastStatus == 429) {
                    break;
                }
            }
            assertThat(lastStatus)
                    .as("Expected 429 Too Many Requests on %s after burst", ep[0])
                    .isEqualTo(429);
        }
    }

    @Test
    @DisplayName("User signup/login sets HttpOnly SameSite=Strict refresh cookie without exposing refreshToken in JSON, and refresh enforces CSRF Origin")
    void userAuthUsesHttpOnlyCookieAndCsrfOriginValidation() throws Exception {
        String email = "cookie-user-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz";
        String signupPayload = objectMapper.writeValueAsString(java.util.Map.of(
                "email", email,
                "password", "StrongUserPassword_2026!",
                "displayName", "Cookie Tester",
                "tenantName", "Cookie Studio",
                "ageConfirmed18Plus", true,
                "termsAccepted", true
        ));

        MvcResult signupRes = mockMvc.perform(post("/api/v1/auth/signup")
                        .header("X-Forwarded-For", "10.99.2.10")
                        .header("Origin", "http://localhost:3000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(signupPayload))
                .andExpect(status().isCreated())
                .andReturn();

        JsonNode signupJson = objectMapper.readTree(signupRes.getResponse().getContentAsString());
        assertThat(signupJson.path("token").asText()).isNotBlank();
        assertThat(signupJson.path("refreshToken").isNull() || signupJson.path("refreshToken").asText("").isEmpty())
                .as("refreshToken must not be exposed in HTTP JSON response body")
                .isTrue();

        List<String> setCookies = signupRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE);
        String refreshSetCookie = setCookies.stream()
                .filter(c -> c.startsWith("kidstoon_refresh_token="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing kidstoon_refresh_token Set-Cookie header"));
        assertThat(refreshSetCookie).contains("HttpOnly");
        assertThat(refreshSetCookie).contains("SameSite=Strict");
        assertThat(refreshSetCookie).contains("Path=/api/v1/auth");

        Cookie refreshCookie = signupRes.getResponse().getCookie("kidstoon_refresh_token");
        assertThat(refreshCookie).isNotNull();

        // CSRF: Foreign origin must be rejected on cookie refresh
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", "10.99.2.11")
                        .header("Origin", "https://evil.attacker.com")
                        .cookie(refreshCookie))
                .andExpect(status().isForbidden());

        // CSRF: Missing Origin & Referer on cookie refresh must be rejected
        mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", "10.99.2.12")
                        .cookie(refreshCookie))
                .andExpect(status().isForbidden());

        // Allowed Origin rotates cookie and returns new access token (still hiding refreshToken from JSON)
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/auth/refresh")
                        .header("X-Forwarded-For", "10.99.2.13")
                        .header("Origin", "http://localhost:3000")
                        .cookie(refreshCookie))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode refreshJson = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        assertThat(refreshJson.path("token").asText()).isNotBlank();
        assertThat(refreshJson.path("refreshToken").isNull() || refreshJson.path("refreshToken").asText("").isEmpty()).isTrue();

        Cookie rotatedCookie = refreshRes.getResponse().getCookie("kidstoon_refresh_token");
        assertThat(rotatedCookie).isNotNull();
        assertThat(rotatedCookie.getValue()).isNotEqualTo(refreshCookie.getValue());

        // Logout clears cookie and revokes token
        MvcResult logoutRes = mockMvc.perform(post("/api/v1/auth/logout")
                        .header("X-Forwarded-For", "10.99.2.14")
                        .header("Origin", "http://localhost:3000")
                        .cookie(rotatedCookie))
                .andExpect(status().isOk())
                .andReturn();

        String clearedCookie = logoutRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("kidstoon_refresh_token="))
                .findFirst()
                .orElse("");
        assertThat(clearedCookie).contains("Max-Age=0");
    }

    @Test
    @DisplayName("Staff MFA returns step/accessToken/staff, sets 8h HttpOnly cookie, refreshes without Bearer, and enforces 8h cap")
    void staffAuthUsesHttpOnlyCookieAndEnforces8HourSessionCap() throws Exception {
        String rawTotp = totpService.generateSecret();
        StaffUser staff = StaffUser.builder()
                .email("cookie-staff-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash(passwordEncoder.encode("VeryStrongStaffPass_2026!"))
                .displayName("Cookie Admin")
                .role(StaffRole.SUPERADMIN)
                .status(StaffUserStatus.ACTIVE)
                .mfaEnabled(true)
                .mfaSecret(encryptionService.encrypt(rawTotp))
                .mustChangePassword(false)
                .build();
        staff = staffUserRepository.save(staff);

        String mfaTicket = jwtTokenProvider.generateMfaToken(staff.getId(), "STAFF", UUID.randomUUID().toString());
        String totpCode = computeTotp(rawTotp);

        MvcResult mfaRes = mockMvc.perform(post("/api/v1/staff/auth/mfa")
                        .header("X-Forwarded-For", "10.99.3.10")
                        .header("Origin", "http://localhost:5173")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(java.util.Map.of(
                                "mfaToken", mfaTicket,
                                "code", totpCode
                        ))))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode mfaJson = objectMapper.readTree(mfaRes.getResponse().getContentAsString());
        assertThat(mfaJson.path("step").asText()).isEqualTo("AUTHENTICATED");
        assertThat(mfaJson.path("accessToken").asText()).isNotBlank();
        assertThat(mfaJson.path("staff").path("email").asText()).isEqualTo(staff.getEmail());

        String staffSetCookie = mfaRes.getResponse().getHeaders(HttpHeaders.SET_COOKIE).stream()
                .filter(c -> c.startsWith("kidstoon_staff_refresh_token="))
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing kidstoon_staff_refresh_token Set-Cookie header"));
        assertThat(staffSetCookie).contains("HttpOnly");
        assertThat(staffSetCookie).contains("SameSite=Strict");
        assertThat(staffSetCookie).contains("Path=/api/v1/staff/auth");

        Cookie staffCookie = mfaRes.getResponse().getCookie("kidstoon_staff_refresh_token");
        assertThat(staffCookie).isNotNull();

        // Foreign origin rejected
        mockMvc.perform(post("/api/v1/staff/auth/refresh")
                        .header("X-Forwarded-For", "10.99.3.11")
                        .header("Origin", "https://evil.attacker.com")
                        .cookie(staffCookie))
                .andExpect(status().isForbidden());

        // Page reload refresh works WITHOUT Authorization Bearer header when valid cookie + Origin provided
        MvcResult refreshRes = mockMvc.perform(post("/api/v1/staff/auth/refresh")
                        .header("X-Forwarded-For", "10.99.3.12")
                        .header("Origin", "http://localhost:5173")
                        .cookie(staffCookie))
                .andExpect(status().isOk())
                .andReturn();

        JsonNode refreshJson = objectMapper.readTree(refreshRes.getResponse().getContentAsString());
        assertThat(refreshJson.path("step").asText()).isEqualTo("AUTHENTICATED");
        assertThat(refreshJson.path("accessToken").asText()).isNotBlank();

        Cookie rotatedStaffCookie = refreshRes.getResponse().getCookie("kidstoon_staff_refresh_token");
        assertThat(rotatedStaffCookie).isNotNull();
        assertThat(rotatedStaffCookie.getValue()).isNotEqualTo(staffCookie.getValue());

        // Verify 8-hour absolute session cap cannot be extended by refresh
        String hash = HashUtils.sha256(rotatedStaffCookie.getValue().getBytes(StandardCharsets.UTF_8));
        StaffRefreshToken dbToken = staffRefreshTokenRepository.findByTokenHash(hash).orElseThrow();
        dbToken.setSessionExpiresAt(Instant.now().minusSeconds(60));
        staffRefreshTokenRepository.save(dbToken);

        mockMvc.perform(post("/api/v1/staff/auth/refresh")
                        .header("X-Forwarded-For", "10.99.3.13")
                        .header("Origin", "http://localhost:5173")
                        .cookie(rotatedStaffCookie))
                .andExpect(status().isUnauthorized());
    }
}
