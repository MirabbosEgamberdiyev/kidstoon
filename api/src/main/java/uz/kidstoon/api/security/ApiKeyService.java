package uz.kidstoon.api.security;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyCreatedResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.ApiKeyResponse;
import uz.kidstoon.api.dto.WebhookAndApiKeyDtos.CreateApiKeyRequest;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.util.HashUtils;
import uz.kidstoon.domain.entity.ApiKey;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.ApiKeyRepository;
import uz.kidstoon.domain.repository.TenantRepository;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class ApiKeyService {

    private final ApiKeyRepository apiKeyRepository;
    private final TenantRepository tenantRepository;
    private final SecureRandom secureRandom = new SecureRandom();

    @Transactional
    public ApiKeyCreatedResponse createApiKey(UUID tenantId, CreateApiKeyRequest request) {
        Tenant tenant = tenantRepository.findById(tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Tenant not found: " + tenantId));

        byte[] randomBytes = new byte[24];
        secureRandom.nextBytes(randomBytes);
        String hexRandom = HexFormat.of().formatHex(randomBytes);
        String rawKey = "kt_live_" + hexRandom;
        String prefix = rawKey.substring(0, 16);
        String hash = HashUtils.sha256(rawKey);

        String scopes = (request.getScopes() != null && !request.getScopes().isBlank())
                ? request.getScopes()
                : "jobs:read,jobs:write";

        ApiKey entity = ApiKey.builder()
                .tenant(tenant)
                .name(request.getName() != null ? request.getName() : "API Key")
                .keyPrefix(prefix)
                .keyHash(hash)
                .scopes(scopes)
                .revoked(false)
                .expiresAt(request.getExpiresAt())
                .build();

        ApiKey saved = apiKeyRepository.save(entity);
        log.info("Created API Key {} (prefix: {}) for tenant {}", saved.getId(), prefix, tenantId);

        return ApiKeyCreatedResponse.builder()
                .id(saved.getId())
                .name(saved.getName())
                .rawKey(rawKey)
                .keyPrefix(prefix)
                .scopes(saved.getScopes())
                .expiresAt(saved.getExpiresAt())
                .createdAt(saved.getCreatedAt())
                .build();
    }

    @Transactional(readOnly = true)
    public List<ApiKeyResponse> listApiKeys(UUID tenantId) {
        return apiKeyRepository.findByTenantIdAndRevokedFalseOrderByCreatedAtDesc(tenantId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void revokeApiKey(UUID tenantId, UUID keyId) {
        ApiKey apiKey = apiKeyRepository.findByIdAndTenantId(keyId, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "API Key not found: " + keyId));

        apiKey.setRevoked(true);
        apiKeyRepository.save(apiKey);
        log.info("Revoked API Key {} for tenant {}", keyId, tenantId);
    }

    @Transactional
    public Optional<ApiKey> authenticateKey(String rawKey) {
        if (rawKey == null || !rawKey.startsWith("kt_live_")) {
            return Optional.empty();
        }

        String hash = HashUtils.sha256(rawKey);
        Optional<ApiKey> keyOpt = apiKeyRepository.findByKeyHashAndRevokedFalse(hash);

        if (keyOpt.isPresent()) {
            ApiKey key = keyOpt.get();
            if (key.getExpiresAt() != null && key.getExpiresAt().isBefore(Instant.now())) {
                log.warn("API Key {} expired at {}", key.getId(), key.getExpiresAt());
                return Optional.empty();
            }

            key.setLastUsedAt(Instant.now());
            apiKeyRepository.save(key);
            return Optional.of(key);
        }

        return Optional.empty();
    }

    private ApiKeyResponse toResponse(ApiKey k) {
        return ApiKeyResponse.builder()
                .id(k.getId())
                .name(k.getName())
                .keyPrefix(k.getKeyPrefix())
                .scopes(k.getScopes())
                .revoked(k.isRevoked())
                .lastUsedAt(k.getLastUsedAt())
                .expiresAt(k.getExpiresAt())
                .createdAt(k.getCreatedAt())
                .build();
    }
}
