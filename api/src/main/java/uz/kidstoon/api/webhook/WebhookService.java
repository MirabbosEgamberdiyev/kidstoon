package uz.kidstoon.api.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateWebhookRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookDeliveryResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.WebhookDeliveryAttempt;
import uz.kidstoon.domain.entity.WebhookSubscription;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.WebhookDeliveryAttemptRepository;
import uz.kidstoon.domain.repository.WebhookSubscriptionRepository;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookDeliveryAttemptRepository deliveryRepository;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public WebhookResponse createSubscription(UUID tenantId, CreateWebhookRequest request) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        if (request.getUrl() == null || !request.getUrl().startsWith("http")) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Valid HTTP/HTTPS webhook URL is required");
        }

        byte[] secretBytes = new byte[32];
        secureRandom.nextBytes(secretBytes);
        String secret = "whsec_" + HexFormat.of().formatHex(secretBytes);

        String events = (request.getEvents() != null && !request.getEvents().isBlank())
                ? request.getEvents()
                : "job.completed,job.failed,video.published";

        WebhookSubscription subscription = WebhookSubscription.builder()
                .tenant(tenant)
                .url(request.getUrl())
                .secret(secret)
                .events(events)
                .active(true)
                .build();

        WebhookSubscription saved = subscriptionRepository.save(subscription);
        log.info("Created webhook subscription {} for tenant {}", saved.getId(), tenantId);

        return toResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<WebhookResponse> listSubscriptions(UUID tenantId) {
        return subscriptionRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void deleteSubscription(UUID tenantId, UUID subscriptionId) {
        WebhookSubscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Webhook subscription not found: " + subscriptionId));

        subscriptionRepository.delete(sub);
        log.info("Deleted webhook subscription {} for tenant {}", subscriptionId, tenantId);
    }

    @Transactional
    public void dispatchEvent(UUID tenantId, String eventType, Object payload) {
        List<WebhookSubscription> subscriptions = subscriptionRepository.findByTenantIdAndActiveTrue(tenantId);
        if (subscriptions.isEmpty()) {
            return;
        }

        String jsonPayload;
        try {
            jsonPayload = (payload instanceof String s) ? s : objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            log.error("Failed to serialize webhook payload for event {}", eventType, e);
            return;
        }

        for (WebhookSubscription sub : subscriptions) {
            if (matchesEvent(sub.getEvents(), eventType)) {
                sendDelivery(sub, eventType, jsonPayload, 1);
            }
        }
    }

    @Transactional
    public void testWebhook(UUID tenantId, UUID subscriptionId) {
        WebhookSubscription sub = subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Webhook subscription not found: " + subscriptionId));

        Map<String, Object> testPayload = Map.of(
                "event", "ping",
                "message", "KidsToon Studio webhook ping test",
                "subscriptionId", sub.getId().toString()
        );

        try {
            String json = objectMapper.writeValueAsString(testPayload);
            sendDelivery(sub, "ping", json, 1);
        } catch (Exception e) {
            throw new KidsToonException(ErrorCode.INTERNAL_SERVER_ERROR, "Failed to send ping webhook: " + e.getMessage());
        }
    }

    @Transactional(readOnly = true)
    public Page<WebhookDeliveryResponse> getDeliveries(UUID tenantId, UUID subscriptionId, int page, int size) {
        subscriptionRepository.findByIdAndTenantId(subscriptionId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Webhook subscription not found: " + subscriptionId));
        return deliveryRepository.findBySubscriptionIdOrderByCreatedAtDesc(subscriptionId, PageRequest.of(page, size))
                .map(d -> WebhookDeliveryResponse.builder()
                        .id(d.getId())
                        .subscriptionId(d.getSubscription().getId())
                        .eventType(d.getEventType())
                        .statusCode(d.getStatusCode())
                        .attemptNumber(d.getAttemptNumber())
                        .success(d.isSuccess())
                        .createdAt(d.getCreatedAt())
                        .build());
    }

    private void sendDelivery(WebhookSubscription sub, String eventType, String jsonPayload, int attempt) {
        String deliveryId = UUID.randomUUID().toString();
        String signature = calculateHmacSha256(jsonPayload, sub.getSecret());

        Integer statusCode = null;
        String responseBody = null;
        boolean success = false;

        try {
            ClientResponse response = WebClient.create().post()
                    .uri(sub.getUrl())
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header("X-KidsToon-Event", eventType)
                    .header("X-KidsToon-Delivery", deliveryId)
                    .header("X-KidsToon-Signature", "sha256=" + signature)
                    .bodyValue(jsonPayload)
                    .exchange()
                    .block(Duration.ofSeconds(10));

            if (response != null) {
                statusCode = response.statusCode().value();
                responseBody = response.bodyToMono(String.class).block(Duration.ofSeconds(5));
                success = response.statusCode().is2xxSuccessful();
            }
        } catch (Exception e) {
            log.warn("Webhook delivery failed for subscription {}: {}", sub.getId(), e.getMessage());
            responseBody = e.getMessage();
        }

        WebhookDeliveryAttempt record = WebhookDeliveryAttempt.builder()
                .tenant(sub.getTenant())
                .subscription(sub)
                .eventType(eventType)
                .payload(jsonPayload)
                .statusCode(statusCode)
                .attemptNumber(attempt)
                .responseBody(responseBody != null && responseBody.length() > 2000 ? responseBody.substring(0, 2000) : responseBody)
                .success(success)
                .build();
        deliveryRepository.save(record);
    }

    public static String calculateHmacSha256(String data, String key) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] rawHmac = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(rawHmac);
        } catch (Exception e) {
            throw new RuntimeException("Failed to calculate HMAC-SHA256", e);
        }
    }

    private boolean matchesEvent(String subEvents, String eventType) {
        if (subEvents == null || subEvents.isBlank() || subEvents.equals("*")) {
            return true;
        }
        for (String ev : subEvents.split(",")) {
            if (ev.trim().equalsIgnoreCase(eventType) || ev.trim().equalsIgnoreCase("*")) {
                return true;
            }
        }
        return false;
    }

    private WebhookResponse toResponse(WebhookSubscription s) {
        return WebhookResponse.builder()
                .id(s.getId())
                .url(s.getUrl())
                .secret(s.getSecret())
                .events(s.getEvents())
                .active(s.isActive())
                .createdAt(s.getCreatedAt())
                .build();
    }
}
