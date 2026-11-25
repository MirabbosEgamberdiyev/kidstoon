package uz.kidstoon.common.tenant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;

import java.util.UUID;

/**
 * Encapsulates the execution context of the current tenant and caller.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TenantContext {

    private UUID tenantId;
    private UUID userId;
    private TenantRole tenantRole;

    @Builder.Default
    private boolean isStaff = false;

    private StaffRole staffRole;
    private UUID staffId;

    @Builder.Default
    private boolean impersonating = false;

    private String auditReason;

    public static TenantContext of(UUID tenantId, UUID userId, TenantRole role) {
        return TenantContext.builder()
                .tenantId(tenantId)
                .userId(userId)
                .tenantRole(role)
                .build();
    }

    public static TenantContext staff(UUID staffId, StaffRole role, UUID targetTenantId, String auditReason) {
        return TenantContext.builder()
                .staffId(staffId)
                .staffRole(role)
                .isStaff(true)
                .impersonating(targetTenantId != null)
                .tenantId(targetTenantId)
                .auditReason(auditReason)
                .build();
    }
}
