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
  return null;
};

export const setRefreshToken = (_token: string | null, _persistent: boolean = true) => {
  // Scrub any legacy storage keys; refresh tokens reside strictly in HttpOnly cookies.
  localStorage.removeItem('kidstoon_refresh_token');
  sessionStorage.removeItem('kidstoon_refresh_token');
};

let refreshInFlight: Promise<string | null> | null = null;

async function refreshAccessTokenSingleFlight(): Promise<string | null> {
  if (refreshInFlight) {
    return refreshInFlight;
  }

  refreshInFlight = (async () => {
    try {
      const refreshRes = await fetch('/api/v1/auth/refresh', {
        method: 'POST',
        credentials: 'include',
        headers: { 'Content-Type': 'application/json' },
      });

      if (!refreshRes.ok) {
        setAccessToken(null);
        setRefreshToken(null);
        return null;
      }

      const refreshData = await refreshRes.json();
      const newAccessToken: string | undefined = refreshData.token || refreshData.accessToken;
      if (newAccessToken) {
        setAccessToken(newAccessToken);
        return newAccessToken;
      }
      return null;
    } catch {
      setAccessToken(null);
      setRefreshToken(null);
      return null;
    } finally {
      refreshInFlight = null;
    }
  })();

  return refreshInFlight;
}

export class ApiError extends Error {
  constructor(
    public status: number,
    public code: string,
    message: string,
    public details?: Record<string, unknown>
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
  if (!headers.has('Accept-Language')) {
    headers.set('Accept-Language', localStorage.getItem('kidstoon_locale') || 'uz');
  }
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
    credentials: 'include',
    headers,
  });

  // Handle 401 Unauthorized: Single-flight cookie refresh
  if (response.status === 401 && !endpoint.includes('/auth/login') && !endpoint.includes('/auth/refresh') && !endpoint.includes('/auth/signup')) {
    const newAccessToken = await refreshAccessTokenSingleFlight();
    if (newAccessToken) {
      headers.set('Authorization', `Bearer ${newAccessToken}`);
      response = await fetch(url, { ...options, credentials: 'include', headers });
    }
  }

  if (!response.ok) {
    let errorJson: Record<string, unknown> = {};
    try {
      errorJson = (await response.json()) as Record<string, unknown>;
    } catch {
      // not JSON
    }

    const code = typeof errorJson.code === 'string' ? errorJson.code : 'UNKNOWN_ERROR';
    const message =
      (typeof errorJson.message === 'string' && errorJson.message) ||
      (typeof errorJson.detail === 'string' && errorJson.detail) ||
      `Request failed with HTTP ${response.status}`;

    throw new ApiError(response.status, code, message, errorJson);
  }

  if (response.status === 204) {
    return {} as T;
  }

  return response.json();
}
