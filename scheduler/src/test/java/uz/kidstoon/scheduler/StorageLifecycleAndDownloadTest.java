package uz.kidstoon.scheduler;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.scheduler.jobs.StorageLifecycleCleanupJob;
import uz.kidstoon.storage.service.StorageService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StorageLifecycleAndDownloadTest {

    @Mock
    private AssetRepository assetRepository;

    @Mock
    private StorageService storageService;

    private StorageLifecycleCleanupJob cleanupJob;

    @BeforeEach
    void setUp() {
        cleanupJob = new StorageLifecycleCleanupJob(assetRepository, storageService);
    }

    @Test
    @DisplayName("StorageLifecycleCleanupJob deletes expired assets from storage and soft-deletes in repository")
    void testCleanupExpiredAssets() {
        Tenant tenant = Tenant.builder().name("Test Studio").build();
        tenant.setId(UUID.randomUUID());

        Asset explicitExpired = Asset.builder()
                .tenant(tenant)
                .type(AssetType.SCENE_IMAGE)
                .s3Key("tenants/123/assets/scene_1.png")
                .sizeBytes(2048576L)
                .expiresAt(Instant.now().minus(1, ChronoUnit.DAYS))
                .build();
        explicitExpired.setId(UUID.randomUUID());

        Asset transientOld = Asset.builder()
                .tenant(tenant)
                .type(AssetType.SCENE_CLIP)
                .s3Key("tenants/123/assets/clip_1.mp4")
                .sizeBytes(10485760L)
                .build();
        transientOld.setId(UUID.randomUUID());
        transientOld.setCreatedAt(Instant.now().minus(35, ChronoUnit.DAYS));

        when(assetRepository.findByExpiresAtBeforeAndDeletedAtIsNull(any()))
                .thenReturn(List.of(explicitExpired));
        when(assetRepository.findByTypeInAndCreatedAtBeforeAndDeletedAtIsNull(any(), any()))
                .thenReturn(List.of(transientOld));

        cleanupJob.cleanupExpiredAssets();

        verify(storageService).delete("tenants/123/assets/scene_1.png");
        verify(storageService).delete("tenants/123/assets/clip_1.mp4");
        verify(assetRepository, times(2)).save(any(Asset.class));

        assertThat(explicitExpired.getDeletedAt()).isNotNull();
        assertThat(transientOld.getDeletedAt()).isNotNull();
    }
}
