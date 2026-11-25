package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.CreateStylePresetRequest;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.StylePresetResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.StylePreset;
import uz.kidstoon.domain.repository.StylePresetRepository;
import uz.kidstoon.domain.repository.TenantRepository;

import java.util.List;
import java.util.UUID;

@Tag(name = "Style Presets", description = "Management of visual rendering styles, motion prompts, and negative prompts")
@RestController
@RequestMapping("/api/v1/style-presets")
@Profile("!render")
@RequiredArgsConstructor
public class StylePresetController {

    private final StylePresetRepository stylePresetRepository;
    private final TenantRepository tenantRepository;

    @Operation(summary = "Get all visual style presets")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<List<StylePresetResponse>> listPresets() {
        UUID tenantId = TenantContextHolder.requireTenantId();
        List<StylePreset> presets = stylePresetRepository.findAvailableByTenantId(tenantId);
        List<StylePresetResponse> responses = presets.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "Get style preset by ID")
    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<StylePresetResponse> getPresetById(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        StylePreset preset = stylePresetRepository.findAvailableById(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Style preset not found: " + id));
        return ResponseEntity.ok(toResponse(preset));
    }

    @Operation(summary = "Create a new style preset")
    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<StylePresetResponse> createPreset(@Valid @RequestBody CreateStylePresetRequest request) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        StylePreset preset = StylePreset.builder()
                .tenant(tenantRepository.getReferenceById(tenantId))
                .name(request.getName())
                .imageStyleSuffix(request.getImageStyleSuffix())
                .negativePrompt(request.getNegativePrompt() != null ? request.getNegativePrompt() : "")
                .musicStyle("nursery rhyme, cheerful")
                .motionStyle(request.getMotionPrompt() != null ? request.getMotionPrompt() : "gentle 2D animated motion")
                .build();

        StylePreset saved = stylePresetRepository.save(preset);
        return ResponseEntity.ok(toResponse(saved));
    }

    @Operation(summary = "Update an existing style preset")
    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<StylePresetResponse> updatePreset(@PathVariable UUID id, @Valid @RequestBody CreateStylePresetRequest request) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        StylePreset preset = stylePresetRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Style preset not found: " + id));

        preset.setName(request.getName());
        preset.setImageStyleSuffix(request.getImageStyleSuffix());
        if (request.getNegativePrompt() != null) {
            preset.setNegativePrompt(request.getNegativePrompt());
        }
        if (request.getMotionPrompt() != null) {
            preset.setMotionStyle(request.getMotionPrompt());
        }

        StylePreset updated = stylePresetRepository.save(preset);
        return ResponseEntity.ok(toResponse(updated));
    }

    @Operation(summary = "Delete a style preset")
    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<Void> deletePreset(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        StylePreset preset = stylePresetRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Style preset not found: " + id));
        stylePresetRepository.delete(preset);
        return ResponseEntity.noContent().build();
    }

    private StylePresetResponse toResponse(StylePreset preset) {
        return StylePresetResponse.builder()
                .id(preset.getId())
                .name(preset.getName())
                .imageStyleSuffix(preset.getImageStyleSuffix())
                .negativePrompt(preset.getNegativePrompt())
                .motionPrompt(preset.getMotionStyle())
                .createdAt(preset.getCreatedAt())
                .build();
    }
}
