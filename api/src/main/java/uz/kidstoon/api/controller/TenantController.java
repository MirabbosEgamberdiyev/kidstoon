package uz.kidstoon.api.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import uz.kidstoon.api.dto.AuthDtos.InvitationResponseDto;
import uz.kidstoon.api.dto.AuthDtos.InviteMemberRequest;
import uz.kidstoon.api.dto.AuthDtos.TenantMemberDto;
import uz.kidstoon.api.dto.AuthDtos.TenantSummaryDto;
import uz.kidstoon.api.security.AuthExpressions;
import uz.kidstoon.api.service.TenantService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Tag(name = "Tenants", description = "Tenant organization settings, memberships, and team invitations")
@RestController
@RequestMapping("/api/v1/tenants")
@org.springframework.context.annotation.Profile("!render")
@RequiredArgsConstructor
public class TenantController {

    private final TenantService tenantService;

    @Operation(summary = "Get current tenant", description = "Returns active tenant organization metadata")
    @GetMapping("/current")
    @PreAuthorize(AuthExpressions.TENANT_READ)
    public ResponseEntity<TenantSummaryDto> getCurrentTenant() {
        return ResponseEntity.ok(tenantService.getCurrentTenant());
    }

    @Operation(summary = "List current tenant members", description = "Returns all members and roles in the active tenant")
    @GetMapping("/members")
    @PreAuthorize(AuthExpressions.TENANT_READ)
    public ResponseEntity<List<TenantMemberDto>> listMembers() {
        return ResponseEntity.ok(tenantService.listCurrentTenantMembers());
    }

    @Operation(summary = "Invite team member to tenant", description = "Sends email invitation with designated tenant role")
    @PostMapping("/invite")
    @PreAuthorize(AuthExpressions.TENANT_ADMIN)
    public ResponseEntity<InvitationResponseDto> inviteMember(@Valid @RequestBody InviteMemberRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(tenantService.inviteMember(request));
    }

    @Operation(summary = "Switch active tenant session", description = "Issues a new JWT scoped to another tenant the user belongs to")
    @PostMapping("/switch/{tenantId}")
    @PreAuthorize(AuthExpressions.USER_SELF)
    public ResponseEntity<Map<String, String>> switchTenant(@PathVariable UUID tenantId) {
        String newToken = tenantService.switchTenant(tenantId);
        return ResponseEntity.ok(Map.of(
                "token", newToken,
                "tokenType", "Bearer",
                "activeTenantId", tenantId.toString()
        ));
    }
}
