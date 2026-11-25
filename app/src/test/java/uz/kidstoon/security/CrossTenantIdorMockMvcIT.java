package uz.kidstoon.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestInstance;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.beans.factory.annotation.Autowired;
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
import org.testcontainers.containers.PostgreSQLContainer;
import uz.kidstoon.api.security.JwtTokenProvider;
import uz.kidstoon.common.enums.*;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.billing.CreditService;
import uz.kidstoon.domain.entity.*;
import uz.kidstoon.domain.repository.*;
import uz.kidstoon.storage.service.StorageService;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class CrossTenantIdorMockMvcIT {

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

    @MockBean
    private StorageService storageService;

    @Autowired private MockMvc mockMvc;
    @Autowired private ObjectMapper objectMapper;
    @Autowired private JwtTokenProvider jwtTokenProvider;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private CreditService creditService;

    @Autowired private TenantRepository tenantRepository;
    @Autowired private UserAccountRepository userAccountRepository;
    @Autowired private MembershipRepository membershipRepository;
    @Autowired private StaffUserRepository staffUserRepository;
    @Autowired private AppUserRepository appUserRepository;
    @Autowired private SeriesRepository seriesRepository;
    @Autowired private StylePresetRepository stylePresetRepository;
    @Autowired private CartoonCharacterRepository characterRepository;
    @Autowired private VideoJobRepository videoJobRepository;
    @Autowired private ScriptRepository scriptRepository;
    @Autowired private AssetRepository assetRepository;
    @Autowired private YouTubeAccountRepository ytAccountRepository;
    @Autowired private YouTubeChannelRepository ytChannelRepository;
    @Autowired private DistributionTargetRepository targetRepository;
    @Autowired private PublishSlotRepository slotRepository;
    @Autowired private CommentCacheRepository commentCacheRepository;
    @Autowired private WebhookSubscriptionRepository webhookRepository;
    @Autowired private NotificationRepository notificationRepository;
    @Autowired private InvoiceRepository invoiceRepository;

    private Tenant tenantA;
    private Tenant tenantB;
    private String tokenA;
    private String tokenB;
    private String staffSuperadminToken;

    private Series seriesA;
    private StylePreset presetA;
    private StylePreset globalPreset;
    private CartoonCharacter charA;
    private VideoJob jobA;
    private Asset assetA;
    private Asset renderA;
    private YouTubeAccount ytAccountA;
    private YouTubeChannel ytChannelA;
    private DistributionTarget targetA;
    private CommentCache commentA;
    private WebhookSubscription webhookA;
    private Notification notificationA;
    private Invoice invoiceA;

    @BeforeAll
    void initFixtures() {
        when(storageService.generatePresignedUrl(anyString(), any(Duration.class)))
                .thenAnswer(inv -> "https://minio.local/presigned/" + inv.getArgument(0));

        tenantA = tenantRepository.save(Tenant.builder()
                .name("Tenant Alpha " + UUID.randomUUID().toString().substring(0, 6))
                .type(TenantType.TEAM).planId("studio").status(TenantStatus.ACTIVE).country("UZ").build());
        tenantB = tenantRepository.save(Tenant.builder()
                .name("Tenant Beta " + UUID.randomUUID().toString().substring(0, 6))
                .type(TenantType.TEAM).planId("studio").status(TenantStatus.ACTIVE).country("UZ").build());

        creditService.grantCredits(tenantA.getId(), 500L, CreditLedgerReason.ADMIN_ADJUST, "IT setup A", null);
        creditService.grantCredits(tenantB.getId(), 500L, CreditLedgerReason.ADMIN_ADJUST, "IT setup B", null);

        UserAccount userA = userAccountRepository.save(UserAccount.builder()
                .email("alpha-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash(passwordEncoder.encode("StrongPassAlpha2026!"))
                .displayName("Alpha Owner")
                .mfaSecret("SECRET_ALPHA_SHOULD_NOT_LEAK")
                .recoveryCodes(List.of("HASH_ALPHA_1"))
                .status(UserAccountStatus.ACTIVE)
                .emailVerified(true)
                .build());
        membershipRepository.save(Membership.builder().tenant(tenantA).user(userA).role(TenantRole.OWNER).build());
        tokenA = jwtTokenProvider.generateToken(userA, tenantA.getId(), TenantRole.OWNER);

        UserAccount userB = userAccountRepository.save(UserAccount.builder()
                .email("beta-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash(passwordEncoder.encode("StrongPassBeta2026!"))
                .displayName("Beta Owner")
                .mfaSecret("SECRET_BETA_SHOULD_NOT_LEAK")
                .status(UserAccountStatus.ACTIVE)
                .emailVerified(true)
                .build());
        membershipRepository.save(Membership.builder().tenant(tenantB).user(userB).role(TenantRole.OWNER).build());
        tokenB = jwtTokenProvider.generateToken(userB, tenantB.getId(), TenantRole.OWNER);

        AppUser legacyUser = appUserRepository.save(AppUser.builder()
                .email("legacy-leak-check-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash("$argon2id$SECRET_HASH_MUST_NEVER_LEAK")
                .displayName("Legacy User")
                .role(UserRole.EDITOR)
                .active(true)
                .build());

        StaffUser superadmin = staffUserRepository.save(StaffUser.builder()
                .email("idor-admin-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz")
                .passwordHash(passwordEncoder.encode("SuperAdminPass2026!"))
                .displayName("IDOR Admin")
                .role(StaffRole.SUPERADMIN)
                .status(StaffUserStatus.ACTIVE)
                .mfaEnabled(true)
                .build());
        staffSuperadminToken = jwtTokenProvider.generateStaffToken(superadmin);

        globalPreset = stylePresetRepository.save(StylePreset.builder()
                .tenant(null)
                .name("Global Shared Preset")
                .imageStyleSuffix("pixar style")
                .negativePrompt("dark")
                .musicStyle("happy")
                .motionStyle("smooth")
                .build());

        presetA = stylePresetRepository.save(StylePreset.builder()
                .tenant(tenantA)
                .name("Tenant A Private Preset")
                .imageStyleSuffix("a-style")
                .negativePrompt("scary")
                .musicStyle("happy")
                .motionStyle("smooth")
                .build());

        seriesA = seriesRepository.save(Series.builder()
                .tenant(tenantA).name("Alpha Secret Series").description("Private").defaultStyle(presetA).build());

        jobA = videoJobRepository.save(VideoJob.builder()
                .tenant(tenantA).topic("Alpha Secret Topic").languages(List.of("uz")).durationSec(60)
                .series(seriesA).style(presetA).status(JobStatus.AWAITING_APPROVAL).currentStage(StageType.RENDER)
                .creditsReserved(10L).creditsCharged(0L).priority(5).build());

        scriptRepository.save(Script.builder()
                .job(jobA).language("uz").jsonPayload("{\"title\":\"Alpha\",\"scenes\":[{\"sceneIndex\":1,\"durationSec\":60,\"narration\":\"Hi\",\"visualPromptEn\":\"Cute sun\"}]}")
                .validated(true).build());

        assetA = assetRepository.save(Asset.builder()
                .tenant(tenantA).job(jobA).type(AssetType.SCENE_IMAGE).sceneIndex(1).mime("image/png")
                .s3Key("tenants/" + tenantA.getId() + "/jobs/" + jobA.getId() + "/scenes/scene_1.png")
                .sha256("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
                .sizeBytes(1024L).build());

        renderA = assetRepository.save(Asset.builder()
                .tenant(tenantA).job(jobA).type(AssetType.RENDER).format(VideoFormat.LANDSCAPE_16_9).language("uz").mime("video/mp4")
                .s3Key("tenants/" + tenantA.getId() + "/jobs/" + jobA.getId() + "/renders/final.mp4")
                .sha256("a1b2c3d498fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
                .sizeBytes(4096L).build());

        charA = characterRepository.save(CartoonCharacter.builder()
                .tenant(tenantA).series(seriesA).name("Alpha Hero").visualDescriptionEn("Friendly bear").referenceAsset(assetA).seed(42L).build());

        ytAccountA = ytAccountRepository.save(YouTubeAccount.builder()
                .tenant(tenantA).googleSubject("gsub-shared-" + UUID.randomUUID().toString().substring(0, 6))
                .email("yt-alpha@gmail.com").displayName("Alpha YT").tokenStatus(TokenStatus.VALID)
                .scopes(List.of("youtube.upload")).gcpProjectId("proj-a").build());

        ytChannelA = ytChannelRepository.save(YouTubeChannel.builder()
                .tenant(tenantA).account(ytAccountA).channelId("UC_ALPHA_" + UUID.randomUUID().toString().substring(0, 6))
                .title("Alpha Channel").defaultLanguage("uz").defaultPrivacy("private").madeForKidsDefault(true).build());

        targetA = targetRepository.save(DistributionTarget.builder()
                .tenant(tenantA).job(jobA).channel(ytChannelA).format(VideoFormat.LANDSCAPE_16_9).language("uz")
                .title("Alpha Video").description("Secret").status(DistributionStatus.SCHEDULED)
                .idempotencyKey("idem-" + UUID.randomUUID())
                .publishAt(Instant.now().plusSeconds(3600)).build());

        slotRepository.save(PublishSlot.builder()
                .tenant(tenantA).channel(ytChannelA).cronExpression("0 0 18 * * *").timezone("Asia/Tashkent")
                .format(VideoFormat.LANDSCAPE_16_9).active(true).build());

        commentA = commentCacheRepository.save(CommentCache.builder()
                .tenant(tenantA).channel(ytChannelA).youtubeCommentId("yt_cmt_" + UUID.randomUUID().toString().substring(0, 6))
                .videoId("vid_alpha").author("Viewer").text("Nice!").moderationStatus(ModerationStatus.HELD_FOR_REVIEW)
                .fetchedAt(Instant.now()).build());

        webhookA = webhookRepository.save(WebhookSubscription.builder()
                .tenant(tenantA).url("https://alpha.example.com/hook").secret("whsec_alpha_12345")
                .events("job.completed").active(true).build());

        notificationA = notificationRepository.save(Notification.builder()
                .tenant(tenantA).user(legacyUser).title("Alpha Alert").message("Job done").type("INFO").read(false).build());

        invoiceA = invoiceRepository.save(Invoice.builder()
                .tenant(tenantA).invoiceNumber("INV-" + UUID.randomUUID().toString().substring(0, 8))
                .amount(new BigDecimal("199000.00")).currency("UZS").status("PAID")
                .recipientName("Alpha Studio").items("[]").build());
    }

    @Test
    @DisplayName("P0-1: Tenant B cannot read or mutate Tenant A Jobs, Series, Characters, Presets, Assets, or DistributionTargets")
    void crossTenantCoreResourcesAreIsolated() throws Exception {
        // Jobs list & item IDOR
        MvcResult jobsList = mockMvc.perform(get("/api/v1/jobs")
                        .header("X-Forwarded-For", "10.88.1.1")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(jobsList.getResponse().getContentAsString()).doesNotContain(jobA.getId().toString());

        mockMvc.perform(get("/api/v1/jobs/" + jobA.getId())
                        .header("X-Forwarded-For", "10.88.1.2")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/jobs/" + jobA.getId() + "/approve")
                        .header("X-Forwarded-For", "10.88.1.3")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"approved\":true}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/jobs/" + jobA.getId() + "/cancel")
                        .header("X-Forwarded-For", "10.88.1.4")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/jobs/" + jobA.getId() + "/download")
                        .header("X-Forwarded-For", "10.88.1.5")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/jobs/" + jobA.getId() + "/events/ticket")
                        .header("X-Forwarded-For", "10.88.1.6")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Cross-tenant references when creating a Job MUST be rejected
        mockMvc.perform(post("/api/v1/jobs")
                        .header("X-Forwarded-For", "10.88.1.7")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Safe bunny story\",\"language\":\"uz\",\"formats\":[\"LANDSCAPE_16_9\"],\"seriesId\":\"" + seriesA.getId() + "\"}"))
                .andExpect(status().isNotFound());

        mockMvc.perform(post("/api/v1/jobs")
                        .header("X-Forwarded-For", "10.88.1.8")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"topic\":\"Safe bunny story\",\"language\":\"uz\",\"formats\":[\"LANDSCAPE_16_9\"],\"targetChannelIds\":[\"" + ytChannelA.getId() + "\"]}"))
                .andExpect(status().isNotFound());

        // Series
        MvcResult seriesList = mockMvc.perform(get("/api/v1/series")
                        .header("X-Forwarded-For", "10.88.1.9")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(seriesList.getResponse().getContentAsString()).doesNotContain(seriesA.getId().toString());
        mockMvc.perform(get("/api/v1/series/" + seriesA.getId())
                        .header("X-Forwarded-For", "10.88.1.10")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/series/" + seriesA.getId())
                        .header("X-Forwarded-For", "10.88.1.11")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Characters
        MvcResult charList = mockMvc.perform(get("/api/v1/characters")
                        .header("X-Forwarded-For", "10.88.1.12")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(charList.getResponse().getContentAsString()).doesNotContain(charA.getId().toString());
        mockMvc.perform(get("/api/v1/characters/" + charA.getId())
                        .header("X-Forwarded-For", "10.88.1.13")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Style presets: sees global preset, does NOT see Tenant A's preset, cannot edit/delete Tenant A's or global preset
        MvcResult presetList = mockMvc.perform(get("/api/v1/style-presets")
                        .header("X-Forwarded-For", "10.88.1.14")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(presetList.getResponse().getContentAsString())
                .contains(globalPreset.getId().toString())
                .doesNotContain(presetA.getId().toString());
        mockMvc.perform(delete("/api/v1/style-presets/" + presetA.getId())
                        .header("X-Forwarded-For", "10.88.1.15")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/style-presets/" + globalPreset.getId())
                        .header("X-Forwarded-For", "10.88.1.16")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Assets
        mockMvc.perform(get("/api/v1/assets/" + assetA.getId())
                        .header("X-Forwarded-For", "10.88.1.17")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        MvcResult jobAssetsB = mockMvc.perform(get("/api/v1/assets/job/" + jobA.getId())
                        .header("X-Forwarded-For", "10.88.1.18")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(jobAssetsB.getResponse().getContentAsString()).isEqualTo("[]");
    }

    @Test
    @DisplayName("P0-1: Tenant B cannot access Tenant A DistributionTargets, Calendar, Analytics, YouTube, Webhooks, Notifications, or Invoices")
    void crossTenantYouTubeCalendarAndAccountResourcesAreIsolated() throws Exception {
        // Distribution targets
        MvcResult targetsB = mockMvc.perform(get("/api/v1/distribution-targets")
                        .header("X-Forwarded-For", "10.88.2.1")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(targetsB.getResponse().getContentAsString()).doesNotContain(targetA.getId().toString());
        mockMvc.perform(get("/api/v1/distribution-targets/" + targetA.getId())
                        .header("X-Forwarded-For", "10.88.2.2")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Calendar overview & slots
        MvcResult calB = mockMvc.perform(get("/api/v1/calendar")
                        .header("X-Forwarded-For", "10.88.2.3")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(calB.getResponse().getContentAsString()).doesNotContain(targetA.getId().toString());
        mockMvc.perform(post("/api/v1/calendar/targets/" + targetA.getId() + "/reschedule")
                        .header("X-Forwarded-For", "10.88.2.4")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"publishAt\":\"" + Instant.now().plusSeconds(7200) + "\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/calendar/slots/" + ytChannelA.getId())
                        .header("X-Forwarded-For", "10.88.2.5")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());

        // Analytics & YouTube
        mockMvc.perform(get("/api/v1/analytics/channel/" + ytChannelA.getId())
                        .header("X-Forwarded-For", "10.88.2.6")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        MvcResult ytAccsB = mockMvc.perform(get("/api/v1/youtube/accounts")
                        .header("X-Forwarded-For", "10.88.2.7")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(ytAccsB.getResponse().getContentAsString()).doesNotContain(ytAccountA.getId().toString());
        MvcResult ytChansB = mockMvc.perform(get("/api/v1/youtube/channels")
                        .header("X-Forwarded-For", "10.88.2.8")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(ytChansB.getResponse().getContentAsString()).doesNotContain(ytChannelA.getId().toString());
        mockMvc.perform(delete("/api/v1/youtube/accounts/" + ytAccountA.getId())
                        .header("X-Forwarded-For", "10.88.2.9")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/youtube/comments/" + commentA.getId() + "/reply")
                        .header("X-Forwarded-For", "10.88.2.10")
                        .header("Authorization", "Bearer " + tokenB)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"replyText\":\"Hack\"}"))
                .andExpect(status().isNotFound());

        // Webhooks deliveries, Notifications, Invoices
        mockMvc.perform(get("/api/v1/webhooks/" + webhookA.getId() + "/deliveries")
                        .header("X-Forwarded-For", "10.88.2.11")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/notifications/" + notificationA.getId() + "/read")
                        .header("X-Forwarded-For", "10.88.2.12")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/billing/invoices/" + invoiceA.getId() + "/html")
                        .header("X-Forwarded-For", "10.88.2.13")
                        .header("Authorization", "Bearer " + tokenB))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("P1-10: Tenant & Staff responses use safe DTOs and never serialize passwordHash, mfaSecret, recoveryCodes, or tokenHash")
    void responsesNeverExposeSensitiveCredentials() throws Exception {
        String membersJson = mockMvc.perform(get("/api/v1/tenants/members")
                        .header("X-Forwarded-For", "10.88.3.1")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(membersJson).doesNotContain("passwordHash", "mfaSecret", "SECRET_ALPHA_SHOULD_NOT_LEAK", "recoveryCodes", "HASH_ALPHA_1");

        String inviteJson = mockMvc.perform(post("/api/v1/tenants/invite")
                        .header("X-Forwarded-For", "10.88.3.2")
                        .header("Authorization", "Bearer " + tokenA)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"invite-" + UUID.randomUUID().toString().substring(0, 6) + "@kidstoon.uz\",\"role\":\"EDITOR\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertThat(inviteJson).doesNotContain("tokenHash", "passwordHash", "mfaSecret", "invitedBy");

        String staffUsersJson = mockMvc.perform(get("/api/v1/staff/tenant-users")
                        .header("X-Forwarded-For", "10.88.3.3")
                        .header("Authorization", "Bearer " + staffSuperadminToken))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertThat(staffUsersJson).doesNotContain("passwordHash", "SECRET_HASH_MUST_NEVER_LEAK");
    }

    @Test
    @DisplayName("P1-17 & SSE & P1-16: Strict storage key prefix, authenticated single-use DB SSE ticket, and per-tenant YouTube subject")
    void storageKeySseTicketAndYouTubeTenantScopeEnforced() throws Exception {
        // P1-17: keys without tenants/{tenantId}/ prefix MUST be rejected
        assertThatThrownBy(() -> TenantStorageKeyResolver.validateOwnership("jobs/" + jobA.getId() + "/renders/final.mp4", tenantB.getId()))
                .isInstanceOf(KidsToonException.class);

        // SSE: unauthenticated /events without ticket MUST be 401/403 (not permitAll)
        int noTicketStatus = mockMvc.perform(get("/api/v1/jobs/" + jobA.getId() + "/events")
                        .header("X-Forwarded-For", "10.88.4.1"))
                .andReturn().getResponse().getStatus();
        assertThat(noTicketStatus).isIn(401, 403);

        // Tenant A issues ticket -> works once -> second use fails (single-use)
        String ticketRes = mockMvc.perform(post("/api/v1/jobs/" + jobA.getId() + "/events/ticket")
                        .header("X-Forwarded-For", "10.88.4.2")
                        .header("Authorization", "Bearer " + tokenA))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        String ticket = objectMapper.readTree(ticketRes).path("ticket").asText();
        assertThat(ticket).isNotBlank();

        mockMvc.perform(get("/api/v1/jobs/" + jobA.getId() + "/events")
                        .queryParam("ticket", ticket)
                        .header("X-Forwarded-For", "10.88.4.3"))
                .andExpect(status().isOk());

        int replayStatus = mockMvc.perform(get("/api/v1/jobs/" + jobA.getId() + "/events")
                        .queryParam("ticket", ticket)
                        .header("X-Forwarded-For", "10.88.4.4"))
                .andReturn().getResponse().getStatus();
        assertThat(replayStatus).isIn(401, 403);

        // P1-16: same google_subject allowed across Tenant A and Tenant B separately
        YouTubeAccount secondTenantSameSubject = ytAccountRepository.save(YouTubeAccount.builder()
                .tenant(tenantB)
                .googleSubject(ytAccountA.getGoogleSubject())
                .email("yt-alpha@gmail.com")
                .displayName("Beta Copy of YT")
                .tokenStatus(TokenStatus.VALID)
                .scopes(List.of("youtube.upload"))
                .gcpProjectId("proj-b")
                .build());
        assertThat(secondTenantSameSubject.getId()).isNotNull();
    }
}
