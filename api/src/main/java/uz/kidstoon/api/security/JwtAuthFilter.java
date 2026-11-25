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
                UUID userId = tokenProvider.getUserIdFromToken(token);
                boolean isStaff = tokenProvider.isStaffFromToken(token);

                List<SimpleGrantedAuthority> authorities = new ArrayList<>();

                if (isStaff) {
                    StaffRole staffRole = tokenProvider.getStaffRoleFromToken(token);
                    authorities.add(new SimpleGrantedAuthority("ROLE_STAFF"));
                    if (staffRole != null) {
                        authorities.add(new SimpleGrantedAuthority("ROLE_STAFF_" + staffRole.name()));
                    }

                    // Check for staff impersonation header
                    String targetTenantHeader = request.getHeader("X-Tenant-Id");
                    String auditReason = request.getHeader("X-Audit-Reason");
                    UUID impersonatedTenantId = null;
                    if (StringUtils.hasText(targetTenantHeader)) {
                        try {
                            impersonatedTenantId = UUID.fromString(targetTenantHeader);
                        } catch (IllegalArgumentException ignored) {
                        }
                    }

                    TenantContext staffCtx = TenantContext.staff(userId, staffRole, impersonatedTenantId, auditReason);
                    TenantContextHolder.setContext(staffCtx);

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(email, null, authorities);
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

                    UsernamePasswordAuthenticationToken authentication =
                            new UsernamePasswordAuthenticationToken(email, null, authorities);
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
