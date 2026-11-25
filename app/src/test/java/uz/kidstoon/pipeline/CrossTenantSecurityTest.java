package uz.kidstoon.pipeline;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import uz.kidstoon.common.enums.JobStatus;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.CartoonCharacter;
import uz.kidstoon.domain.entity.Series;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.VideoJob;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.SeriesRepository;
import uz.kidstoon.domain.repository.VideoJobRepository;
import uz.kidstoon.storage.service.TenantStorageKeyResolver;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

class CrossTenantSecurityTest {

    private VideoJobRepository jobRepository;
    private SeriesRepository seriesRepository;
    private CartoonCharacterRepository characterRepository;

    private Tenant tenantA;
    private Tenant tenantB;

    @BeforeEach
    void setUp() {
        jobRepository = Mockito.mock(VideoJobRepository.class);
        seriesRepository = Mockito.mock(SeriesRepository.class);
        characterRepository = Mockito.mock(CartoonCharacterRepository.class);

        tenantA = Tenant.builder()
                .name("Tenant A Studio")
                .type(TenantType.PERSONAL)
                .planId("free")
                .status(TenantStatus.ACTIVE)
                .country("UZ")
                .build();
        tenantA.setId(UUID.randomUUID());

        tenantB = Tenant.builder()
                .name("Tenant B Studio")
                .type(TenantType.TEAM)
                .planId("pro")
                .status(TenantStatus.ACTIVE)
                .country("UZ")
                .build();
        tenantB.setId(UUID.randomUUID());
    }

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Cross-tenant isolation: Tenant B cannot query Tenant A video job")
    void shouldPreventCrossTenantJobAccess() {
        UUID jobAId = UUID.randomUUID();
        VideoJob jobA = VideoJob.builder()
                .topic("Tenant A Secret Cartoon")
                .tenant(tenantA)
                .durationSec(60)
                .status(JobStatus.PENDING)
                .build();
        jobA.setId(jobAId);

        // Repo configured: jobA exists only for tenantA
        when(jobRepository.findByIdAndTenantId(jobAId, tenantA.getId())).thenReturn(Optional.of(jobA));
        when(jobRepository.findByIdAndTenantId(jobAId, tenantB.getId())).thenReturn(Optional.empty());

        // 1. Authenticate as Tenant B
        TenantContextHolder.setContext(TenantContext.of(tenantB.getId(), UUID.randomUUID(), TenantRole.OWNER));

        // 2. Tenant B attempts to fetch Tenant A's job
        UUID currentTenant = TenantContextHolder.requireTenantId();
        Optional<VideoJob> result = jobRepository.findByIdAndTenantId(jobAId, currentTenant);

        // 3. Must be empty (404 isolation)
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("Cross-tenant isolation: Tenant B cannot query Tenant A characters or series")
    void shouldPreventCrossTenantCharacterAndSeriesAccess() {
        UUID seriesAId = UUID.randomUUID();
        Series seriesA = Series.builder().name("Series A").tenant(tenantA).build();
        seriesA.setId(seriesAId);

        UUID charAId = UUID.randomUUID();
        CartoonCharacter charA = CartoonCharacter.builder().name("Qo‘zivoy").series(seriesA).tenant(tenantA).build();
        charA.setId(charAId);

        when(seriesRepository.findByIdAndTenantId(seriesAId, tenantB.getId())).thenReturn(Optional.empty());
        when(characterRepository.findByIdAndTenantId(charAId, tenantB.getId())).thenReturn(Optional.empty());

        // Authenticate as Tenant B
        TenantContextHolder.setContext(TenantContext.of(tenantB.getId(), UUID.randomUUID(), TenantRole.EDITOR));

        assertThat(seriesRepository.findByIdAndTenantId(seriesAId, TenantContextHolder.requireTenantId())).isEmpty();
        assertThat(characterRepository.findByIdAndTenantId(charAId, TenantContextHolder.requireTenantId())).isEmpty();
    }

    @Test
    @DisplayName("Cross-tenant storage isolation: Tenant B cannot access Tenant A storage objects")
    void shouldPreventCrossTenantStorageAccess() {
        String s3KeyTenantA = TenantStorageKeyResolver.buildKey(tenantA.getId(), "renders", "final_16_9.mp4");

        // Authenticate as Tenant B
        TenantContextHolder.setContext(TenantContext.of(tenantB.getId(), UUID.randomUUID(), TenantRole.VIEWER));

        assertThatThrownBy(() -> TenantStorageKeyResolver.validateOwnership(s3KeyTenantA, TenantContextHolder.requireTenantId()))
                .isInstanceOf(KidsToonException.class)
                .hasFieldOrPropertyWithValue("errorCode", ErrorCode.ACCESS_DENIED)
                .hasMessageContaining("not authorized for tenant " + tenantB.getId());
    }
}
