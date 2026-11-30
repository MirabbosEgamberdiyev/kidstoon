package uz.kidstoon.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateApiKeyRequest;
import uz.kidstoon.api.security.ApiKeyService;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.common.enums.CreditLedgerReason;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.StaffUserStatus;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.Membership;
import uz.kidstoon.domain.entity.StaffAuditLog;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.MembershipRepository;
import uz.kidstoon.domain.repository.StaffAuditLogRepository;
import uz.kidstoon.domain.repository.StaffUserRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class RoleMatrixAndRbacMockMvcIT {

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
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private ApiKeyService apiKeyService;
    @Autowired private CreditService creditService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private StaffUserRepository staffUserRepository;
    @Autowired private StaffAuditLogRepository staffAuditLogRepository;

    @Value("${kidstoon.telegram.webhook-secret}")
    private String telegramWebhookSecret;

    private Tenant tenant;
    private String ownerToken;
    private String adminToken;
    private String editorToken;
    private String viewerToken;
    private String readApiKey;
    private String writeApiKey;

    private StaffUser superadmin;
    private StaffUser support;
    private StaffUser finance;
    private StaffUser moderator;

    private String superadminToken;
    private String supportToken;
    private String financeToken;
    private String moderatorToken;
    private String impersonationToken;

    @BeforeAll
    void initFixtures() {
        tenant = Tenant.builder()
                .name("RBAC Test Studio " + UUID.randomUUID().toString().substring(0, 6))
                .type(TenantType.TEAM)
                .planId("studio")
                .status(TenantStatus.ACTIVE)
                .country("UZ")
                .build();
        tenant = tenantRepository.save(tenant);
        creditService.grantCredits(tenant.getId(), 500L, CreditLedgerReason.ADMIN_ADJUST, "IT setup", null);

        ownerToken = createTenantUserToken(TenantRole.OWNER);
        adminToken = createTenantUserToken(TenantRole.ADMIN);
        editorToken = createTenantUserToken(TenantRole.EDITOR);
        viewerToken = createTenantUserToken(TenantRole.VIEWER);

        readApiKey = apiKeyService.createApiKey(
                tenant.getId(),
                new CreateApiKeyRequest("Read Only Key", "READ", null)
        ).getRawKey();
        writeApiKey = apiKeyService.createApiKey(
                tenant.getId(),
                new CreateApiKeyRequest("Write Key", "READ,WRITE", null)
        ).getRawKey();

        superadmin = createStaffUser(StaffRole.SUPERADMIN);
        support = createStaffUser(StaffRole.SUPPORT);
        finance = createStaffUser(StaffRole.FINANCE);
        moderator = createStaffUser(StaffRole.MODERATOR);

        superadminToken = jwtTokenProvider.generateStaffToken(superadmin);
        supportToken = jwtTokenProvider.generateStaffToken(support);
        financeToken = jwtTokenProvider.generateStaffToken(finance);
        moderatorToken = jwtTokenProvider.generateStaffToken(moderator);
        impersonationToken = jwtTokenProvider.generateImpersonationToken(
                support,
                tenant.getId(),
                "Investigating billing view for customer ticket #991"
        );
    }

    private String createTenantUserToken(TenantRole role) {
        UserAccount user = UserAccount.builder()
                .email("rbac-" + role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash(passwordEncoder.encode("StrongPassword2026!"))
                .displayName("User " + role.name())
                .status(UserAccountStatus.ACTIVE)
                .emailVerified(true)
                .build();
        user = userAccountRepository.save(user);
        membershipRepository.save(Membership.builder()
                .user(user)
                .tenant(tenant)
                .role(role)
                .build());
        return jwtTokenProvider.generateToken(user, tenant.getId(), role);
    }

    private StaffUser createStaffUser(StaffRole role) {
        StaffUser staff = StaffUser.builder()
                .email("staff-" + role.name().toLowerCase() + "-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash(passwordEncoder.encode("StaffStrongPassword2026!"))
                .displayName("Staff " + role.name())
                .role(role)
                .status(StaffUserStatus.ACTIVE)
                .mfaEnabled(true)
                .build();
        return staffUserRepository.save(staff);
    }

    @Test
    @DisplayName("@AuthenticationPrincipal binds real UserPrincipal so staff audit records actual caller, not findFirst()")
    void testRealUserPrincipalBindsStaffCallerInsteadOfFindFirstFallback() throws Exception {
        String body = objectMapper.writeValueAsString(java.util.Map.of(
                "tenantId", tenant.getId(),
                "delta", 5,
                "reason", "Verified billing bonus adjustment for caller attribution test"
        ));

        mockMvc.perform(post("/api/v1/staff/billing/adjust-credits")
                        .header("Authorization", "Bearer " + superadminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk());

        List<StaffAuditLog> logs = staffAuditLogRepository.findAll();
        StaffAuditLog latest = logs.stream()
                .filter(l -> "CREDIT_ADJUSTMENT".equals(l.getAction())
                        && l.getReason().contains("caller attribution test"))
                .findFirst()
                .orElseThrow();

        assertThat(latest.getStaffUser()).isNotNull();
        assertThat(latest.getStaffUser().getId()).isEqualTo(superadmin.getId());
    }

    @Test
    @DisplayName("Normal staff token cannot spoof tenant via X-Tenant-Id header")
    void testStaffXTenantIdHeaderIsIgnoredAndDeniedOnTenantEndpoints() throws Exception {
        mockMvc.perform(get("/api/v1/tenants/current")
                        .header("Authorization", "Bearer " + supportToken)
                        .header("X-Tenant-Id", tenant.getId().toString()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Impersonation token grants read-only access with per-request audit log and blocks writes/staff routes")
    void testImpersonationIsReadOnlyAndAuditedPerRequest() throws Exception {
        long beforeCount = staffAuditLogRepository.count();

        // Impersonation can read tenant overview/series
        mockMvc.perform(get("/api/v1/tenants/current")
                        .header("Authorization", "Bearer " + impersonationToken))
                .andExpect(status().isOk());

        long afterCount = staffAuditLogRepository.count();
        assertThat(afterCount).isGreaterThan(beforeCount);
        boolean hasRequestAudit = staffAuditLogRepository.findAll().stream()
                .anyMatch(l -> "IMPERSONATION_REQUEST".equals(l.getAction())
                        && l.getStaffUser() != null
                        && l.getStaffUser().getId().equals(support.getId())
                        && l.getTargetTenant() != null
                        && l.getTargetTenant().getId().equals(tenant.getId()));
        assertThat(hasRequestAudit).isTrue();

        // Impersonation MUST NOT write to tenant data
        mockMvc.perform(post("/api/v1/series")
                        .header("Authorization", "Bearer " + impersonationToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Hack Series\",\"description\":\"Should fail\"}"))
                .andExpect(status().isForbidden());

        // Impersonation MUST NOT access staff routes
        mockMvc.perform(get("/api/v1/staff/overview")
                        .header("Authorization", "Bearer " + impersonationToken))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Telegram webhook fails closed without matching X-Telegram-Bot-Api-Secret-Token")
    void testTelegramWebhookRequiresValidSecretToken() throws Exception {
        String payload = "{\"message\":{\"chat\":{\"id\":12345},\"from\":{\"username\":\"tester\"},\"text\":\"hello\"}}";

        // Missing header
        mockMvc.perform(post("/api/v1/public/telegram/webhook")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        // Wrong secret
        mockMvc.perform(post("/api/v1/public/telegram/webhook")
                        .header("X-Telegram-Bot-Api-Secret-Token", "wrong-secret-token")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        // Valid secret
        mockMvc.perform(post("/api/v1/public/telegram/webhook")
                        .header("X-Telegram-Bot-Api-Secret-Token", telegramWebhookSecret)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk());
    }

    @Test
    @DisplayName("P1-1: Actuator metrics and Swagger docs require STAFF role while liveness/readiness stay open without leaking details")
    void testActuatorAndSwaggerRequireStaffAuth() throws Exception {
        mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk());

        MvcResult healthRes = mockMvc.perform(get("/actuator/health"))
                .andReturn();
        assertThat(healthRes.getResponse().getStatus()).isIn(200, 503);
        assertThat(healthRes.getResponse().getContentAsString()).doesNotContain("components");

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/actuator/metrics")
                        .header("Authorization", "Bearer " + supportToken))
                .andExpect(status().isOk());
    }

    private Stream<Arguments> roleMatrixCases() {
        UUID fakeId = UUID.randomUUID();
        String seriesBody = "{\"title\":\"RBAC Series\",\"description\":\"Test\"}";
        String createStaffBody = "{\"email\":\"new-op@kidstoon.uz\",\"password\":\"VeryStrongStaffPass2026!\",\"displayName\":\"New Op\",\"role\":\"SUPPORT\"}";
        String roleUpdateBody = "{\"role\":\"MODERATOR\"}";
        String adjustBody = "{\"tenantId\":\"" + tenant.getId() + "\",\"delta\":1,\"reason\":\"RBAC matrix test reason\"}";
        String impersonateBody = "{\"targetTenantId\":\"" + tenant.getId() + "\",\"reason\":\"Support check #1234\"}";
        String inviteBody = "{\"email\":\"invitee@kidstoon.uz\",\"role\":\"VIEWER\"}";
        String webhookBody = "{\"url\":\"https://example.com/hook\",\"events\":\"JOB_COMPLETED\"}";
        String takedownBody = "{\"action\":\"REJECT\",\"staffNotes\":\"Not applicable\"}";

        return Stream.of(
                // --- Tenant read access ---
                Arguments.of("OWNER", "GET", "/api/v1/tenants/current", null, true),
                Arguments.of("ADMIN", "GET", "/api/v1/tenants/current", null, true),
                Arguments.of("EDITOR", "GET", "/api/v1/tenants/current", null, true),
                Arguments.of("VIEWER", "GET", "/api/v1/tenants/current", null, true),
                Arguments.of("API_READ", "GET", "/api/v1/tenants/current", null, true),
                Arguments.of("API_WRITE", "GET", "/api/v1/tenants/current", null, true),
                Arguments.of("IMPERSONATION", "GET", "/api/v1/tenants/current", null, true),

                // --- Creative write access (Series / Jobs) ---
                Arguments.of("OWNER", "POST", "/api/v1/series", seriesBody, true),
                Arguments.of("ADMIN", "POST", "/api/v1/series", seriesBody, true),
                Arguments.of("EDITOR", "POST", "/api/v1/series", seriesBody, true),
                Arguments.of("VIEWER", "POST", "/api/v1/series", seriesBody, false),
                Arguments.of("API_READ", "POST", "/api/v1/series", seriesBody, false),
                Arguments.of("API_WRITE", "POST", "/api/v1/series", seriesBody, true),
                Arguments.of("IMPERSONATION", "POST", "/api/v1/series", seriesBody, false),

                // --- Tenant Owner/Admin privileged ops ---
                Arguments.of("OWNER", "POST", "/api/v1/webhooks", webhookBody, true),
                Arguments.of("ADMIN", "POST", "/api/v1/webhooks", webhookBody, true),
                Arguments.of("EDITOR", "POST", "/api/v1/webhooks", webhookBody, false),
                Arguments.of("VIEWER", "POST", "/api/v1/webhooks", webhookBody, false),
                Arguments.of("API_WRITE", "POST", "/api/v1/webhooks", webhookBody, false),
                Arguments.of("IMPERSONATION", "POST", "/api/v1/webhooks", webhookBody, false),

                Arguments.of("OWNER", "POST", "/api/v1/tenants/invite", inviteBody, true),
                Arguments.of("EDITOR", "POST", "/api/v1/tenants/invite", inviteBody, false),
                Arguments.of("VIEWER", "POST", "/api/v1/tenants/invite", inviteBody, false),
                Arguments.of("API_WRITE", "POST", "/api/v1/tenants/invite", inviteBody, false),

                Arguments.of("ADMIN", "DELETE", "/api/v1/compliance/account", "{\"confirmation\":\"DELETE\"}", false),
                Arguments.of("VIEWER", "DELETE", "/api/v1/compliance/account", "{\"confirmation\":\"DELETE\"}", false),

                // --- Tenant users blocked from Staff & Admin routes ---
                Arguments.of("OWNER", "GET", "/api/v1/staff/overview", null, false),
                Arguments.of("OWNER", "GET", "/api/v1/users", null, false),
                Arguments.of("OWNER", "GET", "/api/v1/audit-logs", null, false),
                Arguments.of("OWNER", "GET", "/api/v1/cost-reports/summary", null, false),
                Arguments.of("OWNER", "PUT", "/api/v1/settings", "{}", false),

                // --- Staff user CRUD & Role update: SUPERADMIN ONLY ---
                Arguments.of("SUPERADMIN", "GET", "/api/v1/staff/users", null, true),
                Arguments.of("SUPPORT", "GET", "/api/v1/staff/users", null, false),
                Arguments.of("FINANCE", "GET", "/api/v1/staff/users", null, false),
                Arguments.of("MODERATOR", "GET", "/api/v1/staff/users", null, false),

                Arguments.of("SUPPORT", "POST", "/api/v1/staff/users", createStaffBody, false),
                Arguments.of("FINANCE", "PUT", "/api/v1/staff/users/" + fakeId + "/role", roleUpdateBody, false),

                // --- Staff billing adjust-credits & refund: SUPERADMIN ONLY (FINANCE can read payments/revenue & cost-reports) ---
                Arguments.of("SUPERADMIN", "POST", "/api/v1/staff/billing/adjust-credits", adjustBody, true),
                Arguments.of("SUPPORT", "POST", "/api/v1/staff/billing/adjust-credits", adjustBody, false),
                Arguments.of("FINANCE", "POST", "/api/v1/staff/billing/adjust-credits", adjustBody, false),
                Arguments.of("MODERATOR", "POST", "/api/v1/staff/billing/adjust-credits", adjustBody, false),

                Arguments.of("FINANCE", "GET", "/api/v1/staff/billing/revenue", null, true),
                Arguments.of("SUPPORT", "GET", "/api/v1/staff/billing/revenue", null, false),
                Arguments.of("MODERATOR", "GET", "/api/v1/staff/billing/revenue", null, false),

                Arguments.of("FINANCE", "GET", "/api/v1/cost-reports/summary", null, true),
                Arguments.of("SUPPORT", "GET", "/api/v1/cost-reports/summary", null, false),

                // --- Impersonation issuance: SUPERADMIN & SUPPORT only ---
                Arguments.of("SUPERADMIN", "POST", "/api/v1/staff/impersonate", impersonateBody, true),
                Arguments.of("SUPPORT", "POST", "/api/v1/staff/impersonate", impersonateBody, true),
                Arguments.of("FINANCE", "POST", "/api/v1/staff/impersonate", impersonateBody, false),
                Arguments.of("MODERATOR", "POST", "/api/v1/staff/impersonate", impersonateBody, false),

                // --- Moderation / Takedowns: SUPERADMIN & MODERATOR ---
                Arguments.of("MODERATOR", "GET", "/api/v1/staff/moderation/flagged-tenants", null, true),
                Arguments.of("FINANCE", "GET", "/api/v1/staff/moderation/flagged-tenants", null, false),
                Arguments.of("FINANCE", "POST", "/api/v1/staff/takedowns/" + fakeId + "/action", takedownBody, false),

                // --- Legacy ROLE_ADMIN endpoints migrated to STAFF_SUPERADMIN ---
                Arguments.of("SUPERADMIN", "GET", "/api/v1/users", null, true),
                Arguments.of("SUPPORT", "GET", "/api/v1/users", null, false),
                Arguments.of("SUPERADMIN", "GET", "/api/v1/audit-logs", null, true),
                Arguments.of("SUPPORT", "GET", "/api/v1/audit-logs", null, false),
                Arguments.of("SUPERADMIN", "PUT", "/api/v1/settings", "{}", true),
                Arguments.of("SUPPORT", "PUT", "/api/v1/settings", "{}", false)
        );
    }

    private final java.util.concurrent.atomic.AtomicInteger ipSeq = new java.util.concurrent.atomic.AtomicInteger(10);

    @ParameterizedTest(name = "{0} {1} {2} -> allowed={4}")
    @MethodSource("roleMatrixCases")
    @DisplayName("RBAC Role Matrix enforcement across tenant, API key, impersonation, and staff roles")
    void testRoleMatrix(String actor, String method, String path, String body, boolean expectedAllowed) throws Exception {
        MockHttpServletRequestBuilder req = switch (method) {
            case "GET" -> get(path);
            case "POST" -> post(path);
            case "PUT" -> put(path);
            case "DELETE" -> delete(path);
            default -> throw new IllegalArgumentException("Unsupported method: " + method);
        };
        int seq = ipSeq.incrementAndGet();
        req.header("X-Forwarded-For", "10.20." + (seq / 250) + "." + (seq % 250 + 1));

        switch (actor) {
            case "OWNER" -> req.header("Authorization", "Bearer " + ownerToken);
            case "ADMIN" -> req.header("Authorization", "Bearer " + adminToken);
            case "EDITOR" -> req.header("Authorization", "Bearer " + editorToken);
            case "VIEWER" -> req.header("Authorization", "Bearer " + viewerToken);
            case "API_READ" -> req.header("X-API-Key", readApiKey);
            case "API_WRITE" -> req.header("X-API-Key", writeApiKey);
            case "IMPERSONATION" -> req.header("Authorization", "Bearer " + impersonationToken);
            case "SUPERADMIN" -> req.header("Authorization", "Bearer " + superadminToken);
            case "SUPPORT" -> req.header("Authorization", "Bearer " + supportToken);
            case "FINANCE" -> req.header("Authorization", "Bearer " + financeToken);
            case "MODERATOR" -> req.header("Authorization", "Bearer " + moderatorToken);
            default -> throw new IllegalArgumentException("Unknown actor: " + actor);
        }

        if (body != null) {
            req.contentType(MediaType.APPLICATION_JSON).content(body);
        }

        MvcResult result = mockMvc.perform(req).andReturn();
        int status = result.getResponse().getStatus();

        if (expectedAllowed) {
            assertThat(status)
                    .as("Expected non-401/403 for %s %s %s, got %d (%s)", actor, method, path, status, result.getResponse().getContentAsString())
                    .isNotIn(401, 403);
        } else {
            assertThat(status)
                    .as("Expected 403 FORBIDDEN for %s %s %s, got %d (%s)", actor, method, path, status, result.getResponse().getContentAsString())
                    .isIn(401, 403);
        }
    }
}
