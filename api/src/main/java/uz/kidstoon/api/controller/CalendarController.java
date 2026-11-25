package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.CalendarAndAnalyticsDtos.PublishSlotRequest;
import uz.kidstoon.api.dto.CalendarAndAnalyticsDtos.PublishSlotResponse;
import uz.kidstoon.api.dto.CalendarAndAnalyticsDtos.RescheduleRequest;
import uz.kidstoon.api.dto.JobDtos.DistributionTargetResponse;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.PublishSlot;
import uz.kidstoon.scheduler.calendar.ContentCalendarService;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Tag(name = "Content Calendar", description = "Publishing schedule overview, recurring slots, and target rescheduling")
@RestController
@RequestMapping("/api/v1/calendar")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class CalendarController {

    private final ContentCalendarService calendarService;

    @Operation(summary = "Get calendar schedule overview for date range")
    @GetMapping
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<List<DistributionTargetResponse>> getCalendarOverview(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant start,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant end
    ) {
        Instant startTime = (start != null) ? start : Instant.now().minus(7, ChronoUnit.DAYS);
        Instant endTime = (end != null) ? end : Instant.now().plus(30, ChronoUnit.DAYS);

        List<DistributionTarget> targets = calendarService.getCalendarOverview(startTime, endTime);
        List<DistributionTargetResponse> response = targets.stream()
                .map(this::toTargetResponse)
                .toList();

        return ResponseEntity.ok(response);
    }

    @Operation(summary = "Configure a recurring publish slot for a channel")
    @PostMapping("/slots")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    public ResponseEntity<PublishSlotResponse> createSlot(@Valid @RequestBody PublishSlotRequest request) {
        PublishSlot slot = calendarService.createSlot(
                request.getChannelId(),
                request.getCronExpression(),
                request.getTimezone(),
                request.getFormat()
        );
        return ResponseEntity.ok(toSlotResponse(slot));
    }

    @Operation(summary = "Get configured publish slots for a channel")
    @GetMapping("/slots/{channelId}")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_READ)
    public ResponseEntity<List<PublishSlotResponse>> getChannelSlots(@PathVariable UUID channelId) {
        List<PublishSlotResponse> slots = calendarService.getChannelSlots(channelId).stream()
                .map(this::toSlotResponse)
                .toList();
        return ResponseEntity.ok(slots);
    }

    @Operation(summary = "Reschedule a distribution target to a new publish timestamp")
    @PostMapping("/targets/{targetId}/reschedule")
    @org.springframework.security.access.prepost.PreAuthorize(uz.kidstoon.api.security.AuthExpressions.TENANT_WRITE)
    public ResponseEntity<DistributionTargetResponse> rescheduleTarget(
            @PathVariable UUID targetId,
            @Valid @RequestBody RescheduleRequest request
    ) {
        DistributionTarget target = calendarService.rescheduleTarget(targetId, request.getPublishAt());
        return ResponseEntity.ok(toTargetResponse(target));
    }

    private PublishSlotResponse toSlotResponse(PublishSlot slot) {
        return PublishSlotResponse.builder()
                .id(slot.getId())
                .channelId(slot.getChannel().getId())
                .channelTitle(slot.getChannel().getTitle())
                .cronExpression(slot.getCronExpression())
                .timezone(slot.getTimezone())
                .format(slot.getFormat())
                .active(slot.isActive())
                .build();
    }

    private DistributionTargetResponse toTargetResponse(DistributionTarget target) {
        return DistributionTargetResponse.builder()
                .id(target.getId())
                .channelId(target.getChannel().getId())
                .channelTitle(target.getChannel().getTitle())
                .format(target.getFormat())
                .language(target.getLanguage())
                .title(target.getTitle())
                .description(target.getDescription())
                .privacyStatus(target.getPrivacyStatus())
                .publishAt(target.getPublishAt())
                .status(target.getStatus())
                .youtubeVideoId(target.getYoutubeVideoId())
                .bytesUploaded(target.getBytesUploaded())
                .lastError(target.getLastError())
                .build();
    }
}
