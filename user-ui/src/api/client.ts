// API Client for KidsToon Studio User-UI
// Handles authentication headers, token storage, 401 refresh token rotation, and error mapping

let inMemoryAccessToken: string | null = null;
let activeTenantId: string | null = null;

export const setAccessToken = (token: string | null) => {
  inMemoryAccessToken = token;
};

export const getAccessToken = () => inMemoryAccessToken;

export const setActiveTenantId = (tenantId: string | null) => {
  activeTenantId = tenantId;
  if (tenantId) {
    localStorage.setItem('kidstoon_tenant_id', tenantId);
  } else {
    localStorage.removeItem('kidstoon_tenant_id');
  }
};

export const getActiveTenantId = (): string | null => {
  if (activeTenantId) return activeTenantId;
  return localStorage.getItem('kidstoon_tenant_id');
};

export const getRefreshToken = (): string | null => {
  return localStorage.getItem('kidstoon_refresh_token') || sessionStorage.getItem('kidstoon_refresh_token');
};

export const setRefreshToken = (token: string | null, persistent: boolean = true) => {
  if (!token) {
    localStorage.removeItem('kidstoon_refresh_token');
    sessionStorage.removeItem('kidstoon_refresh_token');
    return;
  }
  if (persistent) {
    localStorage.setItem('kidstoon_refresh_token', token);
    sessionStorage.removeItem('kidstoon_refresh_token');
  } else {
    sessionStorage.setItem('kidstoon_refresh_token', token);
    localStorage.removeItem('kidstoon_refresh_token');
  }
};

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public details?: any
  ) {
    super(message);
    this.name = 'ApiError';
  }
}

export async function apiClient<T>(
  endpoint: string,
  options: RequestInit = {}
): Promise<T> {
  const headers = new Headers(options.headers || {});
  if (!headers.has('Content-Type') && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }

  if (inMemoryAccessToken && !headers.has('Authorization')) {
    headers.set('Authorization', `Bearer ${inMemoryAccessToken}`);
  }

  const tenant = getActiveTenantId();
  if (tenant && !headers.has('X-Tenant-Id')) {
    headers.set('X-Tenant-Id', tenant);
  }

  const url = endpoint.startsWith('http') ? endpoint : `/api/v1${endpoint.startsWith('/') ? '' : '/'}${endpoint}`;

  let response = await fetch(url, {
    ...options,
    headers,
  });

  // Handle 401 Unauthorized: Attempt token refresh
  if (response.status === 401 && !endpoint.includes('/auth/login') && !endpoint.includes('/auth/refresh') && !endpoint.includes('/auth/signup')) {
    const storedRefresh = getRefreshToken();
    if (storedRefresh) {
      try {
        const refreshRes = await fetch('/api/v1/auth/refresh', {
          method: 'POST',
          headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ refreshToken: storedRefresh }),
        });

        if (refreshRes.ok) {
          const refreshData = await refreshRes.json();
          const newAccessToken = refreshData.token || refreshData.accessToken;
          const newRefreshToken = refreshData.refreshToken;

          if (newAccessToken) {
            setAccessToken(newAccessToken);
            if (newRefreshToken) {
              const isPersistent = !!localStorage.getItem('kidstoon_refresh_token');
              setRefreshToken(newRefreshToken, isPersistent);
            }
            headers.set('Authorization', `Bearer ${newAccessToken}`);
            // Retry original request
            response = await fetch(url, { ...options, headers });
          }
        } else {
          setAccessToken(null);
          setRefreshToken(null);
        }
      } catch (e) {
        setAccessToken(null);
        setRefreshToken(null);
      }
    }
  }

  if (!response.ok) {
    let errorJson: any = {};
    try {
      errorJson = await response.json();
    } catch {
      // not JSON
    }

    throw new ApiError(
      response.status,
      errorJson.code || 'UNKNOWN_ERROR',
      errorJson.message || `Request failed with HTTP ${response.status}`,
      errorJson
    );
  }

  if (response.status === 204) {
    return {} as T;
  }

  return response.json();
}
