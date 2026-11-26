package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.SystemSettingsResponse;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.UpdateSystemSettingsRequest;

import java.math.BigDecimal;

@Tag(name = "System Settings", description = "Global runtime configuration, provider routing, and operational budget parameters")
@RestController
@RequestMapping("/api/v1/settings")
@Profile("!render")
@RequiredArgsConstructor
public class SystemSettingsController {

    @Value("${kidstoon.render.shorts-max-sec:60}")
    private int shortsMaxSeconds;

    @Value("${kidstoon.providers.llm.model:gemini-flash-latest}")
    private String llmModel;

    @Value("${kidstoon.providers.music.type:MOCK}")
    private String musicProviderType;

    @Value("${kidstoon.providers.image.type:MOCK}")
    private String imageProviderType;

    @Value("${kidstoon.providers.video.type:MOCK}")
    private String videoProviderType;

    @Value("${kidstoon.budget.per-job-usd:5.00}")
    private BigDecimal budgetPerJobUsd;

    @Value("${kidstoon.budget.per-day-usd:50.00}")
    private BigDecimal budgetPerDayUsd;

    @Value("${kidstoon.youtube.quota.daily-limit-per-project:10000}")
    private int youtubeDailyQuotaLimit;

    @Value("${kidstoon.youtube.anti-duplication-guard:true}")
    private boolean antiDuplicationGuard;

    @Operation(summary = "Get current system configuration settings")
    @GetMapping
    @PreAuthorize("hasRole('STAFF')")
    public ResponseEntity<SystemSettingsResponse> getSettings() {
        return ResponseEntity.ok(SystemSettingsResponse.builder()
                .shortsMaxSeconds(shortsMaxSeconds)
                .activeLlmModel(llmModel)
                .activeMusicProvider(musicProviderType)
                .activeImageProvider(imageProviderType)
                .activeVideoProvider(videoProviderType)
                .budgetPerJobUsd(budgetPerJobUsd)
                .budgetPerDayUsd(budgetPerDayUsd)
                .youtubeDailyQuotaLimit(youtubeDailyQuotaLimit)
                .antiDuplicationGuard(antiDuplicationGuard)
                .build());
    }

    @Operation(summary = "Update dynamic system configuration settings")
    @PutMapping
    @PreAuthorize("hasRole('STAFF_SUPERADMIN')")
    public ResponseEntity<SystemSettingsResponse> updateSettings(@RequestBody UpdateSystemSettingsRequest request) {
        if (request.getShortsMaxSeconds() != null) {
            this.shortsMaxSeconds = request.getShortsMaxSeconds();
        }
        if (request.getBudgetPerJobUsd() != null) {
            this.budgetPerJobUsd = request.getBudgetPerJobUsd();
        }
        if (request.getBudgetPerDayUsd() != null) {
            this.budgetPerDayUsd = request.getBudgetPerDayUsd();
        }
        if (request.getAntiDuplicationGuard() != null) {
            this.antiDuplicationGuard = request.getAntiDuplicationGuard();
        }

        return getSettings();
    }
}
