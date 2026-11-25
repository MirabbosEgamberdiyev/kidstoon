package uz.kidstoon.api.security;

/**
 * Compile-time SpEL constants for method-level @PreAuthorize RBAC enforcement.
 */
public final class AuthExpressions {

    private AuthExpressions() {
    }

    public static final String TENANT_READ =
            "hasAnyRole('TENANT_OWNER', 'TENANT_ADMIN', 'TENANT_EDITOR', 'TENANT_VIEWER') "
                    + "or (hasRole('API_CLIENT') and hasAuthority('SCOPE_READ'))";

    public static final String TENANT_WRITE =
            "hasAnyRole('TENANT_OWNER', 'TENANT_ADMIN', 'TENANT_EDITOR') "
                    + "or (hasRole('API_CLIENT') and hasAuthority('SCOPE_WRITE'))";

    public static final String TENANT_ADMIN =
            "hasAnyRole('TENANT_OWNER', 'TENANT_ADMIN')";

    public static final String TENANT_OWNER_SELF =
            "hasRole('TENANT_OWNER') and !hasRole('IMPERSONATION') and !hasRole('API_CLIENT')";

    public static final String USER_SELF =
            "hasRole('USER') and !hasRole('IMPERSONATION') and !hasRole('API_CLIENT')";
}
