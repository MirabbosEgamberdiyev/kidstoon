package uz.kidstoon.api.webhook;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ReactorClientHttpConnector;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.netty.http.client.HttpClient;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateWebhookRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookDeliveryResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.security.SsrfValidator;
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
public class WebhookService {

    private final WebhookSubscriptionRepository subscriptionRepository;
    private final WebhookDeliveryAttemptRepository deliveryRepository;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;
    private final SsrfValidator ssrfValidator;
    private final WebClient webClient;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public WebhookService(
            WebhookSubscriptionRepository subscriptionRepository,
            WebhookDeliveryAttemptRepository deliveryRepository,
            TenantRepository tenantRepository,
            ObjectMapper objectMapper,
            SsrfValidator ssrfValidator,
            WebClient.Builder webClientBuilder
    ) {
        this.subscriptionRepository = subscriptionRepository;
        this.deliveryRepository = deliveryRepository;
        this.tenantRepository = tenantRepository;
        this.objectMapper = objectMapper;
        this.ssrfValidator = ssrfValidator != null ? ssrfValidator : new SsrfValidator();
        HttpClient httpClient = HttpClient.create()
                .responseTimeout(Duration.ofSeconds(10));
        this.webClient = (webClientBuilder != null ? webClientBuilder : WebClient.builder())
                .clientConnector(new ReactorClientHttpConnector(httpClient))
                .build();
    }

    public WebhookService(
            WebhookSubscriptionRepository subscriptionRepository,
            WebhookDeliveryAttemptRepository deliveryRepository,
            TenantRepository tenantRepository,
            ObjectMapper objectMapper
    ) {
        this(subscriptionRepository, deliveryRepository, tenantRepository, objectMapper,
                new SsrfValidator(), WebClient.builder());
    }

    @Transactional
    public WebhookResponse createSubscription(UUID tenantId, CreateWebhookRequest request) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        ssrfValidator.validateSafeUrl(request.getUrl());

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
            ssrfValidator.validateSafeUrl(sub.getUrl());
            record DeliveryHttpResult(int code, String body) {}
            DeliveryHttpResult res = webClient.post()
                    .uri(sub.getUrl())
                    .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                    .header("X-KidsToon-Event", eventType)
                    .header("X-KidsToon-Delivery", deliveryId)
                    .header("X-KidsToon-Signature", "sha256=" + signature)
                    .bodyValue(jsonPayload)
                    .exchangeToMono(resp -> {
                        int code = resp.statusCode().value();
                        return resp.bodyToMono(String.class)
                                .defaultIfEmpty("")
                                .map(body -> new DeliveryHttpResult(code, body));
                    })
                    .block(Duration.ofSeconds(10));

            if (res != null) {
                statusCode = res.code();
                responseBody = res.body();
                success = res.code() >= 200 && res.code() < 300;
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
