package uz.kidstoon.api.controller.webhook;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateWebhookRequest;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookDeliveryResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.WebhookResponse;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.api.webhook.WebhookService;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    @GetMapping
    public ResponseEntity<List<WebhookResponse>> listWebhooks(@AuthenticationPrincipal UserPrincipal principal) {
        UUID tenantId = getTenantId(principal);
        return ResponseEntity.ok(webhookService.listSubscriptions(tenantId));
    }

    @PostMapping
    public ResponseEntity<WebhookResponse> createWebhook(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody CreateWebhookRequest request
    ) {
        UUID tenantId = getTenantId(principal);
        WebhookResponse response = webhookService.createSubscription(tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteWebhook(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = getTenantId(principal);
        webhookService.deleteSubscription(tenantId, id);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/test")
    public ResponseEntity<Void> testWebhook(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = getTenantId(principal);
        webhookService.testWebhook(tenantId, id);
        return ResponseEntity.ok().build();
    }

    @GetMapping("/{id}/deliveries")
    public ResponseEntity<Page<WebhookDeliveryResponse>> getDeliveries(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ResponseEntity.ok(webhookService.getDeliveries(id, page, size));
    }

    private UUID getTenantId(UserPrincipal principal) {
        return principal != null && principal.getTenantId() != null
                ? principal.getTenantId()
                : TenantContextHolder.getTenantId().orElse(null);
    }
}
