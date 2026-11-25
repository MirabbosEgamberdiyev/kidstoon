package uz.kidstoon.api.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.ComplianceAndTakedownDtos.TakedownStaffActionRequest;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.enums.DistributionStatus;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.DistributionTarget;
import uz.kidstoon.domain.entity.TakedownRequest;
import uz.kidstoon.domain.repository.DistributionTargetRepository;
import uz.kidstoon.domain.repository.TakedownRequestRepository;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@RestController
@RequestMapping("/api/v1/staff/takedowns")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STAFF')")
public class StaffTakedownController {

    private final TakedownRequestRepository takedownRepository;
    private final DistributionTargetRepository targetRepository;
    private final StaffService staffService;

    @GetMapping
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_MODERATOR', 'STAFF_SUPPORT')")
    public ResponseEntity<Map<String, Object>> listTakedowns(
            @RequestParam(required = false, defaultValue = "ALL") String status,
            @RequestParam(required = false, defaultValue = "0") int page,
            @RequestParam(required = false, defaultValue = "20") int size
    ) {
        PageRequest pageRequest = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<TakedownRequest> results = "ALL".equalsIgnoreCase(status)
                ? takedownRepository.findAll(pageRequest)
                : takedownRepository.findByStatus(status.toUpperCase(), pageRequest);

        return ResponseEntity.ok(Map.of(
                "items", results.getContent(),
                "totalElements", results.getTotalElements(),
                "totalPages", results.getTotalPages(),
                "currentPage", results.getNumber()
        ));
    }

    @PostMapping("/{id}/action")
    @PreAuthorize("hasAnyRole('STAFF_SUPERADMIN', 'STAFF_MODERATOR')")
    @Transactional
    public ResponseEntity<Map<String, Object>> reviewTakedown(
            @PathVariable UUID id,
            @Valid @RequestBody TakedownStaffActionRequest actionRequest
    ) {
        TakedownRequest takedown = takedownRepository.findById(id)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "Takedown request not found"));

        TenantContext ctx = TenantContextHolder.getContext().orElse(null);
        UUID staffId = ctx != null ? ctx.getStaffId() : null;

        String action = actionRequest.getAction().trim().toUpperCase();
        if (!"APPROVE".equals(action) && !"REJECT".equals(action)) {
            throw new KidsToonException(ErrorCode.VALIDATION_FAILED, "Action must be APPROVE or REJECT");
        }

        takedown.setStatus("APPROVE".equals(action) ? "APPROVED" : "REJECTED");
        takedown.setStaffNotes(actionRequest.getStaffNotes());
        takedown.setReviewedByStaffId(staffId);
        takedownRepository.save(takedown);

        // Update corresponding DistributionTargets if matched
        if (takedown.getYoutubeVideoId() != null || takedown.getJob() != null) {
            List<DistributionTarget> targets = targetRepository.findAll().stream()
                    .filter(t -> (takedown.getYoutubeVideoId() != null && takedown.getYoutubeVideoId().equalsIgnoreCase(t.getYoutubeVideoId()))
                            || (takedown.getJob() != null && takedown.getJob().getId().equals(t.getJob().getId())))
                    .toList();

            for (DistributionTarget target : targets) {
                if ("APPROVE".equals(action)) {
                    target.setStatus(DistributionStatus.SKIPPED);
                    target.setTakedownFlagged(true);
                    target.setTakedownReason("Takedown approved by Trust & Safety: " + actionRequest.getStaffNotes());
                } else {
                    target.setTakedownFlagged(false);
                    target.setTakedownReason("Takedown claim rejected: " + actionRequest.getStaffNotes());
                }
                targetRepository.save(target);
            }
        }

        // Record immutable staff audit log
        staffService.recordStaffAudit(
                staffId,
                takedown.getTenant(),
                "TAKEDOWN_" + action,
                actionRequest.getStaffNotes(),
                "127.0.0.1",
                String.format("{\"claimant\":\"%s\",\"copyrightedWork\":\"%s\"}", takedown.getClaimantName(), takedown.getCopyrightedWorkTitle())
        );

        log.info("Staff {} reviewed takedown {}: {}", staffId, id, action);
        return ResponseEntity.ok(Map.of(
                "success", true,
                "ticketId", takedown.getId(),
                "status", takedown.getStatus(),
                "reviewedByStaffId", String.valueOf(staffId)
        ));
    }
}
