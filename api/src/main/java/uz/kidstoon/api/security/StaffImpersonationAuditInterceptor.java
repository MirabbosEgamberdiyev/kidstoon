package uz.kidstoon.api.security;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;
import uz.kidstoon.api.service.StaffService;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.tenant.TenantContext;
import uz.kidstoon.common.tenant.TenantContextHolder;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.repository.TenantRepository;

import java.util.Set;

/**
 * Enforces read-only access and records an immutable per-request audit trail whenever
 * a staff operator accesses tenant endpoints using a signed impersonation token.
 */
@Slf4j
@Component
public class StaffImpersonationAuditInterceptor implements HandlerInterceptor {

    private static final Set<String> READ_ONLY_METHODS = Set.of("GET", "HEAD", "OPTIONS");

    private final StaffService staffService;
    private final TenantRepository tenantRepository;

    public StaffImpersonationAuditInterceptor(
            @Lazy StaffService staffService,
            @Lazy TenantRepository tenantRepository
    ) {
        this.staffService = staffService;
        this.tenantRepository = tenantRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        TenantContext ctx = TenantContextHolder.getContext().orElse(null);
        if (ctx == null || !ctx.isImpersonating()) {
            return true;
        }

        String method = request.getMethod() != null ? request.getMethod().toUpperCase() : "GET";
        boolean readOnly = READ_ONLY_METHODS.contains(method);
        Tenant targetTenant = ctx.getTenantId() != null
                ? tenantRepository.findById(ctx.getTenantId()).orElse(null)
                : null;

        String reason = ctx.getAuditReason() != null && !ctx.getAuditReason().isBlank()
                ? ctx.getAuditReason()
                : "Impersonated read-only session";

        String details = String.format("{\"method\":\"%s\",\"path\":\"%s\",\"allowed\":%b}",
                sanitize(method), sanitize(request.getRequestURI()), readOnly);

        if (ctx.getStaffId() != null) {
            staffService.recordStaffAudit(
                    ctx.getStaffId(),
                    targetTenant,
                    "IMPERSONATION_REQUEST",
                    reason,
                    request.getRemoteAddr(),
                    details
            );
        }

        if (!readOnly) {
            log.warn("Blocked write request {} {} under impersonation token for staff {} on tenant {}",
                    method, request.getRequestURI(), ctx.getStaffId(), ctx.getTenantId());
            throw new KidsToonException(ErrorCode.ACCESS_DENIED, "Impersonation sessions are strictly read-only");
        }

        return true;
    }

    private static String sanitize(String input) {
        return input == null ? "" : input.replace("\"", "").replace("\\", "");
    }
}
