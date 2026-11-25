package uz.kidstoon.api.security;

import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.StaffUser;
import uz.kidstoon.domain.entity.UserAccount;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Getter
public class UserPrincipal implements UserDetails {

    private final UUID id;
    private final String email;
    private final String passwordHash;
    private final String displayName;
    private final boolean active;
    private final boolean locked;
    private final UUID tenantId;
    private final TenantRole tenantRole;
    private final boolean isStaff;
    private final boolean impersonating;
    private final StaffRole staffRole;
    private final Collection<? extends GrantedAuthority> authorities;
    private final AppUser user;

    public UserPrincipal(
            UUID id,
            String email,
            String displayName,
            UUID tenantId,
            TenantRole tenantRole,
            boolean isStaff,
            boolean impersonating,
            StaffRole staffRole,
            Collection<? extends GrantedAuthority> authorities
    ) {
        this.id = id;
        this.email = email;
        this.passwordHash = "";
        this.displayName = displayName;
        this.active = true;
        this.locked = false;
        this.tenantId = tenantId;
        this.tenantRole = tenantRole;
        this.isStaff = isStaff;
        this.impersonating = impersonating;
        this.staffRole = staffRole;
        this.authorities = authorities;
        this.user = null;
    }

    public static UserPrincipal forTenantJwt(
            UUID userId,
            String email,
            String displayName,
            UUID tenantId,
            TenantRole tenantRole,
            Collection<? extends GrantedAuthority> authorities
    ) {
        return new UserPrincipal(userId, email, displayName, tenantId, tenantRole, false, false, null, authorities);
    }

    public static UserPrincipal forImpersonationJwt(
            UUID staffId,
            String email,
            String displayName,
            UUID targetTenantId,
            StaffRole staffRole,
            Collection<? extends GrantedAuthority> authorities
    ) {
        return new UserPrincipal(staffId, email, displayName, targetTenantId, TenantRole.VIEWER, false, true, staffRole, authorities);
    }

    public static UserPrincipal forStaffJwt(
            UUID staffId,
            String email,
            String displayName,
            StaffRole staffRole,
            Collection<? extends GrantedAuthority> authorities
    ) {
        return new UserPrincipal(staffId, email, displayName, null, null, true, false, staffRole, authorities);
    }

    public static UserPrincipal forApiKey(
            UUID keyId,
            String keyLabel,
            UUID tenantId,
            Collection<? extends GrantedAuthority> authorities
    ) {
        return new UserPrincipal(keyId, keyLabel, keyLabel, tenantId, null, false, false, null, authorities);
    }

    // 1. From Multi-Tenant UserAccount
    public UserPrincipal(UserAccount user, UUID tenantId, TenantRole tenantRole) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.displayName = user.getDisplayName();
        this.active = user.getStatus() == UserAccountStatus.ACTIVE;
        this.locked = user.getLockedUntil() != null && user.getLockedUntil().isAfter(Instant.now());
        this.tenantId = tenantId;
        this.tenantRole = tenantRole;
        this.isStaff = false;
        this.impersonating = false;
        this.staffRole = null;
        this.user = null;

        List<SimpleGrantedAuthority> auths = new ArrayList<>();
        auths.add(new SimpleGrantedAuthority("ROLE_USER"));
        if (tenantRole != null) {
            auths.add(new SimpleGrantedAuthority("ROLE_TENANT_" + tenantRole.name()));
        }
        this.authorities = auths;
    }

    // 2. From StaffUser
    public UserPrincipal(StaffUser staff) {
        this.id = staff.getId();
        this.email = staff.getEmail();
        this.passwordHash = staff.getPasswordHash();
        this.displayName = staff.getDisplayName();
        this.active = staff.getStatus().name().equals("ACTIVE");
        this.locked = false;
        this.tenantId = null;
        this.tenantRole = null;
        this.isStaff = true;
        this.impersonating = false;
        this.staffRole = staff.getRole();
        this.user = null;

        List<SimpleGrantedAuthority> auths = new ArrayList<>();
        auths.add(new SimpleGrantedAuthority("ROLE_STAFF"));
        auths.add(new SimpleGrantedAuthority("ROLE_STAFF_" + staff.getRole().name()));
        this.authorities = auths;
    }

    // 3. From Legacy AppUser
    public UserPrincipal(AppUser user) {
        this.id = user.getId();
        this.email = user.getEmail();
        this.passwordHash = user.getPasswordHash();
        this.displayName = user.getDisplayName();
        this.active = user.isActive();
        this.locked = false;
        this.tenantId = null;
        this.tenantRole = TenantRole.VIEWER;
        this.isStaff = false;
        this.impersonating = false;
        this.staffRole = null;
        this.user = user;

        List<SimpleGrantedAuthority> auths = new ArrayList<>();
        auths.add(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()));
        this.authorities = auths;
    }

    public AppUser getUser() {
        if (user != null) {
            return user;
        }
        AppUser synthetic = AppUser.builder()
                .displayName(displayName)
                .email(email)
                .role(uz.kidstoon.common.enums.UserRole.ADMIN)
                .locale("uz")
                .active(active)
                .build();
        synthetic.setId(id);
        return synthetic;
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return authorities;
    }

    @Override
    public String getPassword() {
        return passwordHash;
    }

    @Override
    public String getUsername() {
        return email;
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return !locked;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        return active;
    }
}
