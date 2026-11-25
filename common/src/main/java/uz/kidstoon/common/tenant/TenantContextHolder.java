package uz.kidstoon.common.tenant;

import org.slf4j.MDC;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;

import java.util.Optional;
import java.util.UUID;

/**
 * ThreadLocal holder for the active TenantContext with SLF4J MDC synchronization.
 */
public final class TenantContextHolder {

    public static final String MDC_TENANT_KEY = "tenantId";
    private static final ThreadLocal<TenantContext> CONTEXT = new ThreadLocal<>();

    private TenantContextHolder() {
    }

    public static void setContext(TenantContext context) {
        if (context == null) {
            clear();
            return;
        }
        CONTEXT.set(context);
        if (context.getTenantId() != null) {
            MDC.put(MDC_TENANT_KEY, context.getTenantId().toString());
        } else {
            MDC.remove(MDC_TENANT_KEY);
        }
    }

    public static Optional<TenantContext> getContext() {
        return Optional.ofNullable(CONTEXT.get());
    }

    public static Optional<UUID> getTenantId() {
        return getContext().map(TenantContext::getTenantId);
    }

    public static UUID requireTenantId() {
        return getTenantId().orElseThrow(() ->
                new KidsToonException(ErrorCode.UNAUTHORIZED, "Tenant context is missing or unauthenticated"));
    }

    public static void clear() {
        CONTEXT.remove();
        MDC.remove(MDC_TENANT_KEY);
    }
}
