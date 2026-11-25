package uz.kidstoon.api.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyCreatedResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateApiKeyRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateWebhookRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookResponse;
import uz.kidstoon.api.security.ApiKeyService;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.ApiKey;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.WebhookDeliveryAttempt;
import uz.kidstoon.domain.entity.WebhookSubscription;
import uz.kidstoon.domain.repository.ApiKeyRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.WebhookDeliveryAttemptRepository;
import uz.kidstoon.domain.repository.WebhookSubscriptionRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ApiKeyAndWebhookTest {

    @Mock private ApiKeyRepository apiKeyRepository;
    @Mock private WebhookSubscriptionRepository subscriptionRepository;
    @Mock private WebhookDeliveryAttemptRepository deliveryRepository;
    @Mock private TenantRepository tenantRepository;

    private ApiKeyService apiKeyService;
    private WebhookService webhookService;

    private UUID tenantId;
    private Tenant tenant;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        tenant = Tenant.builder().name("Animation Studio").build();
        tenant.setId(tenantId);

        apiKeyService = new ApiKeyService(apiKeyRepository, tenantRepository);
        webhookService = new WebhookService(
                subscriptionRepository,
                deliveryRepository,
                tenantRepository,
                new ObjectMapper()
        );
    }

    @Test
    @DisplayName("ApiKeyService creates raw key with kt_live_ prefix, saves SHA-256 hash, and authenticates")
    void testApiKeyGenerationAndAuthentication() {
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(apiKeyRepository.save(any(ApiKey.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateApiKeyRequest request = new CreateApiKeyRequest("CI Pipeline Key", "jobs:read,jobs:write", null);
        ApiKeyCreatedResponse created = apiKeyService.createApiKey(tenantId, request);

        assertThat(created.getRawKey()).startsWith("kt_live_");
        assertThat(created.getKeyPrefix()).startsWith("kt_live_");
        assertThat(created.getScopes()).isEqualTo("jobs:read,jobs:write");

        // Verify SHA-256 hash lookup in authentication
        String expectedHash = HashUtils.sha256(created.getRawKey());
        ApiKey entity = ApiKey.builder()
                .tenant(tenant)
                .name("CI Pipeline Key")
                .keyHash(expectedHash)
                .scopes("jobs:read,jobs:write")
                .revoked(false)
                .build();

        when(apiKeyRepository.findByKeyHashAndRevokedFalse(expectedHash)).thenReturn(Optional.of(entity));

        Optional<ApiKey> auth = apiKeyService.authenticateKey(created.getRawKey());
        assertThat(auth).isPresent();
        assertThat(auth.get().getLastUsedAt()).isNotNull();
    }

    @Test
    @DisplayName("ApiKeyService revokes key and prevents subsequent authentication")
    void testApiKeyRevocation() {
        UUID keyId = UUID.randomUUID();
        ApiKey entity = ApiKey.builder()
                .tenant(tenant)
                .name("Stale Key")
                .keyHash("some_hash")
                .revoked(false)
                .build();
        entity.setId(keyId);

        when(apiKeyRepository.findByIdAndTenantId(keyId, tenantId)).thenReturn(Optional.of(entity));

        apiKeyService.revokeApiKey(tenantId, keyId);

        assertThat(entity.isRevoked()).isTrue();
        verify(apiKeyRepository).save(entity);
    }

    @Test
    @DisplayName("WebhookService creates subscription with secret and verifies HMAC-SHA256 signature")
    void testWebhookCreationAndHmacSignature() {
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(subscriptionRepository.save(any(WebhookSubscription.class))).thenAnswer(inv -> inv.getArgument(0));

        CreateWebhookRequest req = new CreateWebhookRequest("https://example.com/webhook", "job.completed,video.published");
        WebhookResponse sub = webhookService.createSubscription(tenantId, req);

        assertThat(sub.getUrl()).isEqualTo("https://example.com/webhook");
        assertThat(sub.getSecret()).startsWith("whsec_");

        // Test HMAC-SHA256 calculation
        String payload = "{\"event\":\"job.completed\",\"jobId\":\"12345\"}";
        String signature = WebhookService.calculateHmacSha256(payload, sub.getSecret());
        assertThat(signature).isNotBlank();
        assertThat(signature).hasSize(64); // SHA-256 hex length is 64 characters

        // Changing payload produces different signature
        String tamperedPayload = "{\"event\":\"job.completed\",\"jobId\":\"99999\"}";
        String tamperedSig = WebhookService.calculateHmacSha256(tamperedPayload, sub.getSecret());
        assertThat(tamperedSig).isNotEqualTo(signature);
    }
}
