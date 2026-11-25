package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.JobDtos.AssetResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.storage.service.StorageService;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Slf4j
@Tag(name = "Media Assets", description = "Direct access to generated audio, images, clips, and final video renders")
@RestController
@RequestMapping("/api/v1/assets")
@org.springframework.context.annotation.Profile("!render")
@org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
@RequiredArgsConstructor
public class AssetController {

    private final AssetRepository assetRepository;
    private final StorageService storageService;

    @Operation(summary = "Get media asset metadata and presigned URL for playback or download")
    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ResponseEntity<AssetResponse> getAsset(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        Asset asset = assetRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Asset not found: " + id));

        return ResponseEntity.ok(toAssetResponse(asset));
    }

    @Operation(summary = "Get all media assets generated for a specific job")
    @GetMapping("/job/{jobId}")
    @Transactional(readOnly = true)
    public ResponseEntity<List<AssetResponse>> getJobAssets(@PathVariable UUID jobId) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        List<AssetResponse> assets = assetRepository.findByJobIdAndTenantId(jobId, tenantId).stream()
                .map(this::toAssetResponse)
                .toList();

        return ResponseEntity.ok(assets);
    }

    private AssetResponse toAssetResponse(Asset asset) {
        String presignedUrl = null;
        try {
            presignedUrl = storageService.generatePresignedUrl(asset.getS3Key(), Duration.ofMinutes(15));
        } catch (Exception e) {
            log.warn("Could not generate presigned URL for asset {}: {}", asset.getId(), e.getMessage());
        }

        return AssetResponse.builder()
                .id(asset.getId())
                .type(asset.getType())
                .sceneIndex(asset.getSceneIndex())
                .format(asset.getFormat())
                .language(asset.getLanguage())
                .mime(asset.getMime())
                .sizeBytes(asset.getSizeBytes())
                .s3Key(asset.getS3Key())
                .presignedUrl(presignedUrl)
                .createdAt(asset.getCreatedAt())
                .build();
    }
}
