package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.storage.service.StorageService;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class StorageLifecycleCleanupJob {

    private final AssetRepository assetRepository;
    private final StorageService storageService;

    private static final Duration RETENTION_PERIOD = Duration.ofDays(30);

    private static final List<AssetType> TRANSIENT_ASSET_TYPES = List.of(
            AssetType.SCENE_IMAGE,
            AssetType.SCENE_CLIP,
            AssetType.PREVIEW,
            AssetType.MUSIC,
            AssetType.VOCALS
    );

    @Scheduled(cron = "${kidstoon.scheduler.cleanup-cron:0 0 3 * * ?}")
    @SchedulerLock(name = "StorageLifecycleCleanupJob", lockAtLeastFor = "PT5M", lockAtMostFor = "PT50M")
    @Transactional
    public void cleanupExpiredAssets() {
        Instant now = Instant.now();
        Instant threshold = now.minus(RETENTION_PERIOD);
        log.info("Starting StorageLifecycleCleanupJob for transient assets created before {}", threshold);

        long totalReclaimedBytes = 0L;
        int totalDeletedObjects = 0;

        // 1. Explicitly expired assets
        List<Asset> explicitExpired = assetRepository.findByExpiresAtBeforeAndDeletedAtIsNull(now);
        for (Asset asset : explicitExpired) {
            try {
                storageService.delete(asset.getS3Key());
                if (asset.getSizeBytes() != null) {
                    totalReclaimedBytes += asset.getSizeBytes();
                }
                totalDeletedObjects++;
                asset.setDeletedAt(now);
                assetRepository.save(asset);
            } catch (Exception e) {
                log.warn("Failed to delete expired asset {} (key: {}): {}",
                        asset.getId(), asset.getS3Key(), e.getMessage());
            }
        }

        // 2. Transient intermediate files exceeding retention threshold
        List<Asset> expiredAssets = assetRepository.findByTypeInAndCreatedAtBeforeAndDeletedAtIsNull(TRANSIENT_ASSET_TYPES, threshold);
        for (Asset asset : expiredAssets) {
            try {
                storageService.delete(asset.getS3Key());
                if (asset.getSizeBytes() != null) {
                    totalReclaimedBytes += asset.getSizeBytes();
                }
                totalDeletedObjects++;
                asset.setDeletedAt(now);
                assetRepository.save(asset);
            } catch (Exception e) {
                log.warn("Failed to delete expired asset {} (key: {}): {}",
                        asset.getId(), asset.getS3Key(), e.getMessage());
            }
        }

        log.info("StorageLifecycleCleanupJob completed: deleted {} objects, reclaimed {} MB",
                totalDeletedObjects, totalReclaimedBytes / (1024 * 1024));
    }
}
