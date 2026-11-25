package uz.kidstoon.api.controller;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.http.ResponseEntity;
import uz.kidstoon.api.controller.notification.NotificationController;
import uz.kidstoon.api.controller.webhook.ApiKeyController;
import uz.kidstoon.api.controller.webhook.WebhookController;
import uz.kidstoon.api.dto.NotificationDtos.NotificationListResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyCreatedResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateApiKeyRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateWebhookRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookResponse;
import uz.kidstoon.api.notification.TelegramNotificationService;
import uz.kidstoon.api.security.ApiKeyService;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.api.webhook.WebhookService;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.NotificationPreferenceRepository;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationAndWebhookControllersTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationPreferenceRepository preferenceRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private UserAccountRepository userAccountRepository;
    @Mock private TelegramNotificationService telegramService;
    @Mock private ApiKeyService apiKeyService;
    @Mock private WebhookService webhookService;

    @InjectMocks private NotificationController notificationController;
    @InjectMocks private ApiKeyController apiKeyController;
    @InjectMocks private WebhookController webhookController;

    private UUID tenantId;
    private UUID userId;
    private UserAccount userAccount;
    private UserPrincipal principal;
    private Tenant tenant;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();

        tenant = Tenant.builder().name("Test Animation Lab").build();
        tenant.setId(tenantId);

        userAccount = UserAccount.builder()
                .email("admin@kidstoon.uz")
                .displayName("Admin")
                .status(UserAccountStatus.ACTIVE)
                .build();
        userAccount.setId(userId);

        principal = new UserPrincipal(userAccount, tenantId, TenantRole.OWNER);
    }

    @Test
    @DisplayName("NotificationController lists notifications and unread count")
    void testListNotifications() {
        AppUser appUser = AppUser.builder().email("admin@kidstoon.uz").build();
        appUser.setId(userId);

        Notification notification = Notification.builder()
                .tenant(tenant)
                .user(appUser)
                .title("Job Ready")
                .message("Your video is ready")
                .type("SUCCESS")
                .read(false)
                .build();
        notification.setId(UUID.randomUUID());
        notification.setCreatedAt(Instant.now());

        when(notificationRepository.findByTenantIdAndUserIdOrderByCreatedAtDesc(eq(tenantId), eq(userId), any()))
                .thenReturn(new PageImpl<>(List.of(notification)));
        when(notificationRepository.countByTenantIdAndUserIdAndReadFalse(tenantId, userId))
                .thenReturn(1L);

        ResponseEntity<NotificationListResponse> response = notificationController.listNotifications(principal, 0, 20);

        assertThat(response.getBody()).isNotNull();
        assertThat(response.getBody().getItems()).hasSize(1);
        assertThat(response.getBody().getItems().get(0).getTitle()).isEqualTo("Job Ready");
        assertThat(response.getBody().getUnreadCount()).isEqualTo(1L);
    }

    @Test
    @DisplayName("NotificationController marks notification read")
    void testMarkAsRead() {
        UUID notifId = UUID.randomUUID();
        AppUser appUser = AppUser.builder().email("admin@kidstoon.uz").build();
        appUser.setId(userId);

        Notification notification = Notification.builder()
                .tenant(tenant)
                .user(appUser)
                .title("Alert")
                .message("Test")
                .read(false)
                .build();
        notification.setId(notifId);

        when(notificationRepository.findByIdAndTenantId(notifId, tenantId)).thenReturn(Optional.of(notification));

        var resp = notificationController.markAsRead(notifId, principal);
        assertThat(resp.getStatusCode().is2xxSuccessful()).isTrue();
        assertThat(notification.isRead()).isTrue();
        verify(notificationRepository).save(notification);
    }

    @Test
    @DisplayName("ApiKeyController creates and lists tenant API keys")
    void testApiKeyEndpoints() {
        ApiKeyCreatedResponse created = ApiKeyCreatedResponse.builder()
                .id(UUID.randomUUID())
                .name("CI Key")
                .rawKey("kt_live_1234567890abcdef")
                .keyPrefix("kt_live_12345678")
                .scopes("jobs:read,jobs:write")
                .createdAt(Instant.now())
                .build();

        when(apiKeyService.createApiKey(eq(tenantId), any())).thenReturn(created);
        when(apiKeyService.listApiKeys(tenantId)).thenReturn(List.of(
                ApiKeyResponse.builder().name("CI Key").keyPrefix("kt_live_12345678").scopes("jobs:read").build()
        ));

        var createResp = apiKeyController.createApiKey(principal, new CreateApiKeyRequest("CI Key", "jobs:read,jobs:write", null));
        assertThat(createResp.getBody()).isNotNull();
        assertThat(createResp.getBody().getRawKey()).startsWith("kt_live_");

        var listResp = apiKeyController.listApiKeys(principal);
        assertThat(listResp.getBody()).hasSize(1);
    }

    @Test
    @DisplayName("WebhookController creates and triggers ping test for webhook")
    void testWebhookEndpoints() {
        UUID subId = UUID.randomUUID();
        WebhookResponse sub = WebhookResponse.builder()
                .id(subId)
                .url("https://client.uz/webhook")
                .secret("whsec_secret123")
                .events("job.completed")
                .active(true)
                .createdAt(Instant.now())
                .build();

        when(webhookService.createSubscription(eq(tenantId), any())).thenReturn(sub);

        var createResp = webhookController.createWebhook(principal, new CreateWebhookRequest("https://client.uz/webhook", "job.completed"));
        assertThat(createResp.getBody()).isNotNull();
        assertThat(createResp.getBody().getUrl()).isEqualTo("https://client.uz/webhook");

        var testResp = webhookController.testWebhook(subId, principal);
        assertThat(testResp.getStatusCode().is2xxSuccessful()).isTrue();
        verify(webhookService).testWebhook(tenantId, subId);
    }
}
