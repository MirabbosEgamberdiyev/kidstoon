package uz.kidstoon.storage.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantStorageKeyResolverTest {

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Should build tenant isolated key adhering to tenants/{tenantId}/{category}/{filename}")
    void shouldBuildTenantKey() {
        UUID tenantId = UUID.randomUUID();
        String key = TenantStorageKeyResolver.buildKey(tenantId, "character_sheet", "hero.png");

        assertThat(key).isEqualTo("tenants/" + tenantId + "/character_sheet/hero.png");
    }

    @Test
    @DisplayName("Should build current tenant key from active TenantContext")
    void shouldBuildCurrentTenantKey() {
        UUID tenantId = UUID.randomUUID();
        TenantContextHolder.setContext(TenantContext.of(tenantId, UUID.randomUUID(), TenantRole.EDITOR));

        String key = TenantStorageKeyResolver.buildCurrentTenantKey("audio", "song.mp3");
        assertThat(key).isEqualTo("tenants/" + tenantId + "/audio/song.mp3");
    }

    @Test
    @DisplayName("Should validate ownership and allow matching tenant key")
    void shouldAllowMatchingTenantKey() {
        UUID tenantId = UUID.randomUUID();
        String key = "tenants/" + tenantId + "/renders/final_16_9.mp4";

        assertThatCode(() -> TenantStorageKeyResolver.validateOwnership(key, tenantId))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("Should reject cross-tenant access when key belongs to different tenant")
    void shouldRejectCrossTenantKeyAccess() {
        UUID tenantA = UUID.randomUUID();
        UUID tenantB = UUID.randomUUID();

        String keyTenantA = "tenants/" + tenantA + "/renders/final_16_9.mp4";

        assertThatThrownBy(() -> TenantStorageKeyResolver.validateOwnership(keyTenantA, tenantB))
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("not authorized for tenant " + tenantB);
    }

    @Test
    @DisplayName("P1-17: Should reject non-tenant legacy storage keys such as jobs/...")
    void shouldRejectNonTenantPrefixKeys() {
        UUID tenantA = UUID.randomUUID();

        assertThatThrownBy(() -> TenantStorageKeyResolver.validateOwnership("jobs/job-1/renders/final.mp4", tenantA))
                .isInstanceOf(KidsToonException.class);
        assertThatThrownBy(() -> TenantStorageKeyResolver.validateOwnership(null, tenantA))
                .isInstanceOf(KidsToonException.class);
    }
}
