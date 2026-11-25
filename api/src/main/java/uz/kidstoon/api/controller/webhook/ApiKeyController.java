package uz.kidstoon.api.controller.webhook;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyCreatedResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateApiKeyRequest;
import uz.kidstoon.api.security.ApiKeyService;
import uz.kidstoon.api.security.UserPrincipal;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.util.List;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/api-keys")
@RequiredArgsConstructor
public class ApiKeyController {

    private final ApiKeyService apiKeyService;

    @GetMapping
    public ResponseEntity<List<ApiKeyResponse>> listApiKeys(@AuthenticationPrincipal UserPrincipal principal) {
        UUID tenantId = getTenantId(principal);
        return ResponseEntity.ok(apiKeyService.listApiKeys(tenantId));
    }

    @PostMapping
    public ResponseEntity<ApiKeyCreatedResponse> createApiKey(
            @AuthenticationPrincipal UserPrincipal principal,
            @RequestBody CreateApiKeyRequest request
    ) {
        UUID tenantId = getTenantId(principal);
        ApiKeyCreatedResponse response = apiKeyService.createApiKey(tenantId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> revokeApiKey(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal principal
    ) {
        UUID tenantId = getTenantId(principal);
        apiKeyService.revokeApiKey(tenantId, id);
        return ResponseEntity.noContent().build();
    }

    private UUID getTenantId(UserPrincipal principal) {
        return principal != null && principal.getTenantId() != null
                ? principal.getTenantId()
                : TenantContextHolder.getTenantId().orElse(null);
    }
}
