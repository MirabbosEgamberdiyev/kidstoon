package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.CharacterResponse;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.CreateCharacterRequest;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.Asset;
import uz.kidstoon.domain.entity.CartoonCharacter;
import uz.kidstoon.domain.entity.Series;
import uz.kidstoon.domain.repository.AssetRepository;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.SeriesRepository;
import uz.kidstoon.storage.service.StorageService;

import java.time.Duration;
import java.util.List;
import java.util.UUID;

@Tag(name = "Cartoon Characters", description = "Management of recurring series characters and visual reference model sheets")
@RestController
@RequestMapping("/api/v1/characters")
@Profile("!render")
@RequiredArgsConstructor
public class CartoonCharacterController {

    private final CartoonCharacterRepository characterRepository;
    private final SeriesRepository seriesRepository;
    private final AssetRepository assetRepository;
    private final StorageService storageService;

    @Operation(summary = "Get all cartoon characters, optionally filtered by series")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<List<CharacterResponse>> listCharacters(@RequestParam(required = false) UUID seriesId) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        List<CartoonCharacter> characters = (seriesId != null)
                ? characterRepository.findByTenantIdAndSeriesId(tenantId, seriesId)
                : characterRepository.findByTenantId(tenantId);

        List<CharacterResponse> responses = characters.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "Get character by ID")
    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<CharacterResponse> getCharacterById(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        CartoonCharacter character = characterRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Character not found: " + id));
        return ResponseEntity.ok(toResponse(character));
    }

    @Operation(summary = "Create a new cartoon character for a series")
    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<CharacterResponse> createCharacter(@Valid @RequestBody CreateCharacterRequest request) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        Series series = seriesRepository.findByIdAndTenantId(request.getSeriesId(), tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Series not found: " + request.getSeriesId()));

        Asset referenceAsset = null;
        if (request.getReferenceAssetId() != null) {
            referenceAsset = assetRepository.findByIdAndTenantId(request.getReferenceAssetId(), tenantId)
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Reference asset not found: " + request.getReferenceAssetId()));
        }

        CartoonCharacter character = CartoonCharacter.builder()
                .tenant(series.getTenant())
                .series(series)
                .name(request.getName())
                .visualDescriptionEn(request.getVisualDescriptionEn())
                .referenceAsset(referenceAsset)
                .seed(request.getSeed() != null ? request.getSeed() : 42L)
                .build();

        CartoonCharacter saved = characterRepository.save(character);
        return ResponseEntity.ok(toResponse(saved));
    }

    @Operation(summary = "Update an existing cartoon character")
    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<CharacterResponse> updateCharacter(@PathVariable UUID id, @Valid @RequestBody CreateCharacterRequest request) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        CartoonCharacter character = characterRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Character not found: " + id));

        if (!character.getSeries().getId().equals(request.getSeriesId())) {
            Series newSeries = seriesRepository.findByIdAndTenantId(request.getSeriesId(), tenantId)
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Series not found: " + request.getSeriesId()));
            character.setSeries(newSeries);
        }

        character.setName(request.getName());
        character.setVisualDescriptionEn(request.getVisualDescriptionEn());
        if (request.getSeed() != null) {
            character.setSeed(request.getSeed());
        }
        if (request.getReferenceAssetId() != null) {
            Asset referenceAsset = assetRepository.findByIdAndTenantId(request.getReferenceAssetId(), tenantId)
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Reference asset not found: " + request.getReferenceAssetId()));
            character.setReferenceAsset(referenceAsset);
        }

        CartoonCharacter updated = characterRepository.save(character);
        return ResponseEntity.ok(toResponse(updated));
    }

    @Operation(summary = "Delete a cartoon character")
    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<Void> deleteCharacter(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        CartoonCharacter character = characterRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Character not found: " + id));
        characterRepository.delete(character);
        return ResponseEntity.noContent().build();
    }

    private CharacterResponse toResponse(CartoonCharacter character) {
        String assetUrl = null;
        if (character.getReferenceAsset() != null) {
            try {
                assetUrl = storageService.generatePresignedUrl(character.getReferenceAsset().getS3Key(), Duration.ofMinutes(15));
            } catch (Exception ignored) {
            }
        }

        return CharacterResponse.builder()
                .id(character.getId())
                .seriesId(character.getSeries() != null ? character.getSeries().getId() : null)
                .seriesTitle(character.getSeries() != null ? character.getSeries().getName() : null)
                .name(character.getName())
                .visualDescriptionEn(character.getVisualDescriptionEn())
                .referenceAssetId(character.getReferenceAsset() != null ? character.getReferenceAsset().getId() : null)
                .referenceAssetUrl(assetUrl)
                .seed(character.getSeed())
                .createdAt(character.getCreatedAt())
                .build();
    }
}
