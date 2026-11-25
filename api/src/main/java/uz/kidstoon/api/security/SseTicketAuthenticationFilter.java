package uz.kidstoon.api.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;
import uz.kidstoon.api.sse.SseTicketService;
import uz.kidstoon.common.enums.TenantRole;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.SseTicket;

import java.io.IOException;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Authenticates GET /api/v1/jobs/{jobId}/(events|progress)?ticket=... using single-use DB-backed SSE tickets.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SseTicketAuthenticationFilter extends OncePerRequestFilter {

    private static final Pattern SSE_JOB_PATH = Pattern.compile("^/api/v1/jobs/([0-9a-fA-F-]{36})/(events|progress)$");

    private final SseTicketService sseTicketService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        boolean tenantContextSetHere = false;

        if ("GET".equalsIgnoreCase(request.getMethod())
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            String rawTicket = request.getParameter("ticket");
            Matcher matcher = SSE_JOB_PATH.matcher(request.getRequestURI());
            if (StringUtils.hasText(rawTicket) && matcher.matches()) {
                try {
                    UUID jobId = UUID.fromString(matcher.group(1));
                    Optional<SseTicket> consumedOpt = sseTicketService.consumeTicket(rawTicket.trim(), jobId);
                    if (consumedOpt.isPresent()) {
                        SseTicket ticket = consumedOpt.get();
                        List<SimpleGrantedAuthority> authorities = List.of(
                                new SimpleGrantedAuthority("ROLE_USER"),
                                new SimpleGrantedAuthority("ROLE_TENANT_VIEWER")
                        );
                        UserPrincipal principal = UserPrincipal.forTenantJwt(
                                ticket.getUserId(),
                                "sse:" + ticket.getUserId(),
                                "SSE Ticket Client",
                                ticket.getTenantId(),
                                TenantRole.VIEWER,
                                authorities
                        );
                        TenantContextHolder.setContext(TenantContext.of(
                                ticket.getTenantId(), ticket.getUserId(), TenantRole.VIEWER));
                        tenantContextSetHere = true;

                        UsernamePasswordAuthenticationToken auth =
                                new UsernamePasswordAuthenticationToken(principal, null, authorities);
                        auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                        SecurityContextHolder.getContext().setAuthentication(auth);
                    }
                } catch (IllegalArgumentException ex) {
                    log.debug("Invalid UUID in SSE path: {}", request.getRequestURI());
                }
            }
        }

        try {
            filterChain.doFilter(request, response);
        } finally {
            if (tenantContextSetHere) {
                TenantContextHolder.clear();
            }
        }
    }
}
