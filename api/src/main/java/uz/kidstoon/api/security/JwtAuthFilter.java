package uz.kidstoon.api.security;

import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.kidstoon.common.enums.StaffRole;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtTokenProvider tokenProvider;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String token = resolveToken(request);

        try {
            if (StringUtils.hasText(token) && tokenProvider.validateToken(token)) {
                Claims claims = tokenProvider.getClaims(token);
                String typ = tokenProvider.getTokenType(claims);
                if (!JwtTokenProvider.TYP_ACCESS.equals(typ) && !JwtTokenProvider.TYP_IMPERSONATION.equals(typ)) {
                    log.warn("Rejected non-access JWT token type '{}' on {}", typ, request.getRequestURI());
                    SecurityContextHolder.clearContext();
                    filterChain.doFilter(request, response);
                    return;
                }

                String email = claims.getSubject();
                String displayName = claims.get("displayName", String.class);
                UUID userId = tokenProvider.getUserIdFromToken(token);
                boolean isStaff = tokenProvider.isStaffFromToken(token);

                List<SimpleGrantedAuthority> authorities = new ArrayList<>();

                if (JwtTokenProvider.TYP_IMPERSONATION.equals(typ)) {
                    UUID targetTenantId = tokenProvider.getTenantIdFromToken(token);
                    String staffIdStr = claims.get("staffId", String.class);
                    UUID staffId = staffIdStr != null ? UUID.fromString(staffIdStr) : userId;
                    StaffRole staffRole = tokenProvider.getStaffRoleFromToken(token);
                    String auditReason = claims.get("auditReason", String.class);

                    if (targetTenantId == null || staffId == null) {
                        log.warn("Rejected malformed impersonation token missing tenantId or staffId");
                        SecurityContextHolder.clearContext();
                        filterChain.doFilter(request, response);
                        return;
                    }

                    // Impersonation strictly forces read-only ROLE_TENANT_VIEWER and never grants STAFF authority
                    authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
                    authorities.add(new SimpleGrantedAuthority("ROLE_TENANT_VIEWER"));
                    authorities.add(new SimpleGrantedAuthority("ROLE_IMPERSONATION"));

                    TenantContext impCtx = TenantContext.builder()
                            .tenantId(targetTenantId)
                            .userId(staffId)
                            .tenantRole(TenantRole.VIEWER)
                            .isStaff(false)
                            .impersonating(true)
                            .staffId(staffId)
                            .staffRole(staffRole)
                            .auditReason(auditReason)
                            .build();
                    TenantContextHolder.setContext(impCtx);

                    UserPrincipal principal = UserPrincipal.forImpersonationJwt(
                            staffId, email, displayName, targetTenantId, staffRole, authorities
                    );
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                } else if (isStaff) {
                    StaffRole staffRole = tokenProvider.getStaffRoleFromToken(token);
                    authorities.add(new SimpleGrantedAuthority("ROLE_STAFF"));
                    if (staffRole != null) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_STAFF_" + staffRole.name()));
                    }

                    // Normal staff tokens MUST NOT honor X-Tenant-Id / X-Audit-Reason header spoofing
                    TenantContext staffCtx = TenantContext.staff(userId, staffRole, null, null);
                    TenantContextHolder.setContext(staffCtx);

                    UserPrincipal principal = UserPrincipal.forStaffJwt(
                            userId, email, displayName, staffRole, authorities
                    );
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);

                } else {
                    UUID tenantId = tokenProvider.getTenantIdFromToken(token);
                    TenantRole tenantRole = tokenProvider.getTenantRoleFromToken(token);

                    authorities.add(new SimpleGrantedAuthority("ROLE_USER"));
                    if (tenantRole != null) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_TENANT_" + tenantRole.name()));
                    }

                    TenantContext userCtx = TenantContext.of(tenantId, userId, tenantRole);
                    TenantContextHolder.setContext(userCtx);

                    UserPrincipal principal = UserPrincipal.forTenantJwt(
                            userId, email, displayName, tenantId, tenantRole, authorities
                    );
                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(principal, null, authorities);
                    authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(authentication);
                }
            }

            filterChain.doFilter(request, response);

        } finally {
            TenantContextHolder.clear();
        }
    }

    private String resolveToken(HttpServletRequest request) {
        String bearerToken = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(bearerToken) && bearerToken.startsWith("Bearer ")) {
            return bearerToken.substring(7);
        }
        return null;
    }
}
