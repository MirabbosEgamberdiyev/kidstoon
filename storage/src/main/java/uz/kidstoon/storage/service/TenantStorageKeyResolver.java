package uz.kidstoon.storage.service;

import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.util.UUID;

/**
 * Enforces S3 key isolation format: tenants/{tenantId}/{category}/{filename}
 * and validates cross-tenant key access.
 */
public final class TenantStorageKeyResolver {

    private static final String TENANT_PREFIX = "tenants/";

    private TenantStorageKeyResolver() {
    }

    public static String buildKey(UUID tenantId, String category, String filename) {
        if (tenantId == null) {
            throw new IllegalArgumentException("tenantId cannot be null for isolated storage key");
        }
        String cleanCategory = category != null ? category.replaceAll("^/+|/+$", "") : "misc";
        String cleanFilename = filename != null ? filename.replaceAll("^/+", "") : UUID.randomUUID().toString();
        return TENANT_PREFIX + tenantId + "/" + cleanCategory + "/" + cleanFilename;
    }

    public static String buildCurrentTenantKey(String category, String filename) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        return buildKey(tenantId, category, filename);
    }

    public static String getTenantPrefix(UUID tenantId) {
        if (tenantId == null) {
            throw new IllegalArgumentException("tenantId cannot be null");
        }
        return TENANT_PREFIX + tenantId + "/";
    }

    public static void validateOwnership(String s3Key, UUID expectedTenantId) {
        if (s3Key == null || expectedTenantId == null || !s3Key.startsWith(TENANT_PREFIX)) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                    "Storage key must belong to a tenant prefix: " + s3Key);
        }

        String remaining = s3Key.substring(TENANT_PREFIX.length());
        int slashIdx = remaining.indexOf('/');
        if (slashIdx <= 0) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Malformed tenant storage key: " + s3Key);
        }

        String keyTenantIdStr = remaining.substring(0, slashIdx);
        try {
            UUID keyTenantId = UUID.fromString(keyTenantIdStr);
            if (!keyTenantId.equals(expectedTenantId)) {
                throw new KidsToonException(ErrorCode.ACCESS_DENIED,
                        "Storage object belongs to tenant " + keyTenantId + ", not authorized for tenant " + expectedTenantId);
            }
        } catch (IllegalArgumentException e) {
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Invalid tenant UUID in storage key: " + keyTenantIdStr);
        }
    }
}
