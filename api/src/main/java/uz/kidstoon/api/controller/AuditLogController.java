package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.dto.CalendarAndAnalyticsDtos.AuditLogResponse;
import uz.kidstoon.domain.entity.AuditLog;
import uz.kidstoon.domain.repository.AuditLogRepository;

@Tag(name = "Audit Logs", description = "Immutable security and operations audit log records")
@RestController
@RequestMapping("/api/v1/audit-logs")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
@PreAuthorize("hasRole('STAFF_SUPERADMIN')")
public class AuditLogController {

    private final AuditLogRepository auditLogRepository;

    @Operation(summary = "Get immutable system audit logs with pagination")
    @GetMapping
    @Transactional(readOnly = true)
    public ResponseEntity<Page<AuditLogResponse>> getAuditLogs(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Pageable pageable = PageRequest.of(page, size);
        Page<AuditLog> auditLogs = auditLogRepository.findAllByOrderByAtDesc(pageable);

        return ResponseEntity.ok(auditLogs.map(this::toResponse));
    }

    private AuditLogResponse toResponse(AuditLog log) {
        return AuditLogResponse.builder()
                .id(log.getId())
                .actorEmail(log.getActor() != null ? log.getActor().getEmail() : "SYSTEM")
                .action(log.getAction())
                .entityType(log.getEntityType())
                .entityId(log.getEntityId())
                .beforeJson(log.getBeforeJson())
                .afterJson(log.getAfterJson())
                .ip(log.getIp())
                .at(log.getAt())
                .build();
    }
}
