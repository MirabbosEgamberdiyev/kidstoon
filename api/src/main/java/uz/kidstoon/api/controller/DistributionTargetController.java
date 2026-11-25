package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.RescheduleTargetRequest;
import uz.kidstoon.api.dto.AdministrationAndContentDtos.TargetDetailResponse;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.enums.PublishMode;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.events.DistributionTriggerEvent;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.outbox.OutboxService;
import uz.kidstoon.domain.repository.DistributionTargetRepository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Slf4j
@Tag(name = "Distribution Targets", description = "Management and rescheduling of multi-channel YouTube video publish targets")
@RestController
@RequestMapping("/api/v1/distribution-targets")
@Profile("!render")
@RequiredArgsConstructor
public class DistributionTargetController {

    private final DistributionTargetRepository targetRepository;
    private final OutboxService outboxService;

    @Operation(summary = "Get distribution targets with optional job or channel filter")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<List<TargetDetailResponse>> listTargets(
            @RequestParam(required = false) UUID jobId,
            @RequestParam(required = false) UUID channelId
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        List<DistributionTarget> targets;
        if (jobId != null) {
            targets = targetRepository.findByJobIdAndTenantId(jobId, tenantId);
        } else if (channelId != null) {
            targets = targetRepository.findByChannelIdAndTenantId(channelId, tenantId);
        } else {
            targets = targetRepository.findByTenantId(tenantId);
        }

        List<TargetDetailResponse> responses = targets.stream().map(this::toResponse).toList();
        return ResponseEntity.ok(responses);
    }

    @Operation(summary = "Get distribution target by ID")
    @GetMapping("/{id}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    @Transactional(readOnly = true)
    public ResponseEntity<TargetDetailResponse> getTargetById(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        DistributionTarget target = targetRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Distribution target not found: " + id));
        return ResponseEntity.ok(toResponse(target));
    }

    @Operation(summary = "Trigger immediate publishing for a target")
    @PostMapping("/{id}/publish-now")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<TargetDetailResponse> publishNow(@PathVariable UUID id) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        DistributionTarget target = targetRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Distribution target not found: " + id));

        if (target.getStatus() == DistributionStatus.PUBLISHED) {
            throw new KidsToonException(ErrorCode.ILLEGAL_STATE_TRANSITION, "Target is already published");
        }

        target.setStatus(DistributionStatus.QUEUED);
        targetRepository.save(target);

        outboxService.publishEvent(
                "DistributionTriggerEvent",
                target.getId().toString(),
                DistributionTriggerEvent.builder()
                        .targetId(target.getId())
                        .jobId(target.getJob().getId())
                        .tenantId(target.getTenant().getId())
                        .channelId(target.getChannel().getId())
                        .format(target.getFormat())
                        .language(target.getLanguage())
                        .timestamp(Instant.now())
                        .build()
        );

        log.info("Immediate publishing triggered for distribution target {}", id);
        return ResponseEntity.ok(toResponse(target));
    }

    @Operation(summary = "Reschedule publishing time for a target")
    @PostMapping("/{id}/reschedule")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    @Transactional
    public ResponseEntity<TargetDetailResponse> rescheduleTarget(
            @PathVariable UUID id,
            @Valid @RequestBody RescheduleTargetRequest request
    ) {
        UUID tenantId = TenantContextHolder.requireTenantId();
        DistributionTarget target = targetRepository.findByIdAndTenantId(id, tenantId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Distribution target not found: " + id));

        if (target.getStatus() == DistributionStatus.PUBLISHED) {
            throw new KidsToonException(ErrorCode.ILLEGAL_STATE_TRANSITION, "Cannot reschedule an already published target");
        }

        target.setPublishAt(request.getScheduledPublishAt());
        DistributionTarget saved = targetRepository.save(target);

        log.info("Rescheduled distribution target {} to {}", id, request.getScheduledPublishAt());
        return ResponseEntity.ok(toResponse(saved));
    }

    private TargetDetailResponse toResponse(DistributionTarget target) {
        String videoUrl = target.getYoutubeVideoId() != null
                ? "https://www.youtube.com/watch?v=" + target.getYoutubeVideoId()
                : null;

        PublishMode mode = "public".equalsIgnoreCase(target.getPrivacyStatus())
                ? (target.getPublishAt() != null ? PublishMode.SCHEDULED : PublishMode.PUBLIC_NOW)
                : PublishMode.REQUIRE_APPROVAL;

        return TargetDetailResponse.builder()
                .id(target.getId())
                .jobId(target.getJob() != null ? target.getJob().getId() : null)
                .channelId(target.getChannel() != null ? target.getChannel().getId() : null)
                .channelTitle(target.getChannel() != null ? target.getChannel().getTitle() : null)
                .format(target.getFormat())
                .language(target.getLanguage())
                .status(target.getStatus())
                .publishMode(mode)
                .scheduledPublishAt(target.getPublishAt())
                .youtubeVideoId(target.getYoutubeVideoId())
                .youtubeVideoUrl(videoUrl)
                .errorMessage(target.getLastError())
                .publishedAt(target.getPublishAt())
                .build();
    }
}
