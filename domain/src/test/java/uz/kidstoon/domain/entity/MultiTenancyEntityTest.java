package uz.kidstoon.domain.entity;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.TenantStatus;
import uz.kidstoon.common.enums.TenantType;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class MultiTenancyEntityTest {

    @Test
    @DisplayName("Should correctly instantiate and link Tenant and Membership entities")
    void shouldCreateTenantAndMembership() {
        Tenant tenant = Tenant.builder()
                .name("Ertaklar Olami Studio")
                .type(TenantType.TEAM)
                .planId("pro")
                .status(TenantStatus.ACTIVE)
                .country("UZ")
                .build();
        tenant.setId(UUID.randomUUID());

        UserAccount user = UserAccount.builder()
                .email("creator@kidstoon.uz")
                .displayName("Farhod Aliyev")
                .passwordHash("$argon2id$v=19$m=65536,t=3,p=1$mockHash")
                .build();
        user.setId(UUID.randomUUID());

        Membership membership = Membership.builder()
                .tenant(tenant)
                .user(user)
                .role(TenantRole.OWNER)
                .build();

        assertThat(membership.getTenant()).isEqualTo(tenant);
        assertThat(membership.getUser()).isEqualTo(user);
        assertThat(membership.getRole()).isEqualTo(TenantRole.OWNER);
    }

    @Test
    @DisplayName("Should correctly instantiate StaffUser and StaffAuditLog")
    void shouldCreateStaffUserAndAuditLog() {
        StaffUser staff = StaffUser.builder()
                .email("admin@kidstoon.com")
                .displayName("Staff Lead")
                .role(StaffRole.SUPERADMIN)
                .passwordHash("mockHash")
                .build();
        staff.setId(UUID.randomUUID());

        StaffAuditLog audit = StaffAuditLog.builder()
                .staffUser(staff)
                .action("SUSPEND_TENANT")
                .reason("Fraud alert verification")
                .build();

        assertThat(audit.getStaffUser()).isEqualTo(staff);
        assertThat(audit.getAction()).isEqualTo("SUSPEND_TENANT");
        assertThat(audit.getReason()).isEqualTo("Fraud alert verification");
    }
}
