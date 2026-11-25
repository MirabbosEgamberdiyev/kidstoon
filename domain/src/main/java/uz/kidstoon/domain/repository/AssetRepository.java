package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.AssetType;
import uz.kidstoon.common.enums.VideoFormat;
import uz.kidstoon.domain.entity.Asset;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AssetRepository extends JpaRepository<Asset, UUID> {

    List<Asset> findByJobId(UUID jobId);

    Optional<Asset> findByIdAndTenantId(UUID id, UUID tenantId);

    List<Asset> findByJobIdAndTenantId(UUID jobId, UUID tenantId);

    List<Asset> findByJobIdAndType(UUID jobId, AssetType type);

    List<Asset> findByJobIdAndTenantIdAndType(UUID jobId, UUID tenantId, AssetType type);

    Optional<Asset> findFirstByJobIdAndTypeAndFormatAndLanguage(
            UUID jobId, AssetType type, VideoFormat format, String language
    );

    Optional<Asset> findFirstByJobIdAndTypeAndSceneIndex(
            UUID jobId, AssetType type, Integer sceneIndex
    );

    Optional<Asset> findFirstByJobIdAndTenantIdAndTypeAndSceneIndex(
            UUID jobId, UUID tenantId, AssetType type, Integer sceneIndex
    );

    Optional<Asset> findFirstByJobIdAndTypeAndSceneIndexAndFormat(
            UUID jobId, AssetType type, Integer sceneIndex, VideoFormat format
    );

    Optional<Asset> findFirstByInputHash(String inputHash);

    List<Asset> findByTypeAndCreatedAtBefore(AssetType type, Instant threshold);

    List<Asset> findByExpiresAtBeforeAndDeletedAtIsNull(Instant now);

    List<Asset> findByTypeInAndCreatedAtBeforeAndDeletedAtIsNull(List<AssetType> types, Instant threshold);
}
