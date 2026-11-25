package uz.kidstoon.common.tenant;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.error.KidsToonException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TenantContextHolderTest {

    @BeforeEach
    @AfterEach
    void cleanUp() {
        TenantContextHolder.clear();
    }

    @Test
    @DisplayName("Should store and retrieve tenant context and sync MDC")
    void shouldSetAndGetTenantContext() {
        UUID tenantId = UUID.randomUUID();
        UUID userId = UUID.randomUUID();

        TenantContext context = TenantContext.of(tenantId, userId, TenantRole.OWNER);
        TenantContextHolder.setContext(context);

        assertThat(TenantContextHolder.getContext()).isPresent();
        assertThat(TenantContextHolder.getTenantId()).contains(tenantId);
        assertThat(TenantContextHolder.requireTenantId()).isEqualTo(tenantId);
        assertThat(MDC.get(TenantContextHolder.MDC_TENANT_KEY)).isEqualTo(tenantId.toString());

        TenantContextHolder.clear();
        assertThat(TenantContextHolder.getContext()).isEmpty();
        assertThat(MDC.get(TenantContextHolder.MDC_TENANT_KEY)).isNull();
    }

    @Test
    @DisplayName("Should throw KidsToonException when requireTenantId called without active context")
    void shouldThrowExceptionWhenTenantIdMissing() {
        assertThatThrownBy(TenantContextHolder::requireTenantId)
                .isInstanceOf(KidsToonException.class)
                .hasMessageContaining("Tenant context is missing");
    }

    @Test
    @DisplayName("Should support staff impersonation context with audit reason")
    void shouldSupportStaffImpersonation() {
        UUID staffId = UUID.randomUUID();
        UUID targetTenantId = UUID.randomUUID();
        String reason = "Support ticket #1042 investigation";

        TenantContext context = TenantContext.staff(staffId, StaffRole.SUPPORT, targetTenantId, reason);
        TenantContextHolder.setContext(context);

        assertThat(TenantContextHolder.getContext()).isPresent();
        TenantContext ctx = TenantContextHolder.getContext().get();
        assertThat(ctx.isStaff()).isTrue();
        assertThat(ctx.isImpersonating()).isTrue();
        assertThat(ctx.getStaffId()).isEqualTo(staffId);
        assertThat(ctx.getStaffRole()).isEqualTo(StaffRole.SUPPORT);
        assertThat(ctx.getTenantId()).isEqualTo(targetTenantId);
        assertThat(ctx.getAuditReason()).isEqualTo(reason);
    }
}
