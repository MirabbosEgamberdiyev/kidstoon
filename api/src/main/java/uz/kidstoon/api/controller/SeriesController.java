package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.CreateSeriesRequest;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.SeriesResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.domain.entity.Series;
import uz.kidstoon.domain.entity.StylePreset;
import uz.kidstoon.domain.repository.CartoonCharacterRepository;
import uz.kidstoon.domain.repository.SeriesRepository;
import uz.kidstoon.domain.repository.StylePresetRepository;

import java.util.List;
import java.util.UUID;

@Tag(name = "Cartoon Series", description = "Management of cartoon series universes, storylines, and persistent characters")
@RestController
@RequestMapping("/api/v1/series")
@Profile("!render")
@RequiredArgsConstructor
public class SeriesController {

    private final SeriesRepository seriesRepository;
    private final StylePresetRepository stylePresetRepository;
    private final CartoonCharacterRepository characterRepository;

    @Operation(summary = "Get all cartoon series")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<List<SeriesResponse>> listSeries() {
        List<Series> seriesList = seriesRepository.findAll();
        List<SeriesResponse> responses = seriesList.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "Get cartoon series by ID")
    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<SeriesResponse> getSeriesById(@PathVariable UUID id) {
        Series series = seriesRepository.findById(id)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Series not found: " + id));
        return ResponseEntity.ok(toResponse(series));
    }

    @Operation(summary = "Create a new cartoon series")
    @PostMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<SeriesResponse> createSeries(@Valid @RequestBody CreateSeriesRequest request) {
        StylePreset style = null;
        if (request.getDefaultStyleId() != null) {
            style = stylePresetRepository.findById(request.getDefaultStyleId())
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Style preset not found: " + request.getDefaultStyleId()));
        }

        Series series = Series.builder()
                .name(request.getTitle())
                .description(request.getDescription())
                .defaultStyle(style)
                .build();

        Series saved = seriesRepository.save(series);
        return ResponseEntity.ok(toResponse(saved));
    }

    @Operation(summary = "Update an existing cartoon series")
    @PutMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<SeriesResponse> updateSeries(@PathVariable UUID id, @Valid @RequestBody CreateSeriesRequest request) {
        Series series = seriesRepository.findById(id)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Series not found: " + id));

        series.setName(request.getTitle());
        series.setDescription(request.getDescription());
        if (request.getDefaultStyleId() != null) {
            StylePreset style = stylePresetRepository.findById(request.getDefaultStyleId())
                    .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Style preset not found: " + request.getDefaultStyleId()));
            series.setDefaultStyle(style);
        } else {
            series.setDefaultStyle(null);
        }

        Series updated = seriesRepository.save(series);
        return ResponseEntity.ok(toResponse(updated));
    }

    @Operation(summary = "Delete a cartoon series")
    @DeleteMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<Void> deleteSeries(@PathVariable UUID id) {
        if (!seriesRepository.existsById(id)) {
            throw new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Series not found: " + id);
        }
        seriesRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private SeriesResponse toResponse(Series series) {
        int charCount = characterRepository.findBySeriesId(series.getId()).size();
        return SeriesResponse.builder()
                .id(series.getId())
                .title(series.getName())
                .description(series.getDescription())
                .defaultStyleId(series.getDefaultStyle() != null ? series.getDefaultStyle().getId() : null)
                .defaultStyleName(series.getDefaultStyle() != null ? series.getDefaultStyle().getName() : null)
                .characterCount(charCount)
                .createdAt(series.getCreatedAt())
                .build();
    }
}
