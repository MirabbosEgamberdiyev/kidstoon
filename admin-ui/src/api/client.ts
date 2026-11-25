import {
  StaffUser,
  StaffLoginResponse,
  Tenant,
  TenantDetailResponse,
  AppUser,
  VideoJob,
  JobStageRun,
  ModerationItem,
  ProvidersHealthResponse,
  YouTubeQuotaResponse,
  PaymentOrder,
  RevenueReport,
  SubscriptionPlan,
  PromoCode,
  ContentPage,
  Announcement,
  StaffAuditLog,
  SystemSettings,
  OverviewMetrics,
  StaffRole,
  StaffUserStatus,
  JobStatus,
  PaymentOrderStatus,
} from '../types';

const API_BASE_URL = '/api/v1';

// In-Memory Token Management (Strictly NO tokens in localStorage)
let inMemoryAccessToken: string | null = null;
let inMemoryRefreshToken: string | null = null;

// Active Impersonation Context (Session Memory)
export interface ImpersonationState {
  tenantId: string;
  tenantName: string;
  reason: string;
  token?: string;
}

let activeImpersonation: ImpersonationState | null = null;

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function setAccessToken(token: string | null) {
  inMemoryAccessToken = token;
}

export function getRefreshToken(): string | null {
  return inMemoryRefreshToken;
}

export function setRefreshToken(token: string | null) {
  inMemoryRefreshToken = token;
}

export function getActiveImpersonation(): ImpersonationState | null {
  return activeImpersonation;
}

export function setActiveImpersonation(state: ImpersonationState | null) {
  activeImpersonation = state;
}

let isRefreshing = false;
let refreshSubscribers: ((token: string) => void)[] = [];

function subscribeTokenRefresh(cb: (token: string) => void) {
  refreshSubscribers.push(cb);
}

function onRefreshed(token: string) {
  refreshSubscribers.forEach((cb) => cb(token));
  refreshSubscribers = [];
}

export async function apiFetch<T>(endpoint: string, options: RequestInit = {}): Promise<T> {
  const headers = new Headers(options.headers || {});

  if (!headers.has('Content-Type') && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }

  // Use impersonation token if active and available, else use staff access token
  const token = activeImpersonation?.token || inMemoryAccessToken;
  if (token) {
    headers.set('Authorization', `Bearer ${token}`);
  }

  if (activeImpersonation) {
    headers.set('X-Tenant-Id', activeImpersonation.tenantId);
    headers.set('X-Audit-Reason', activeImpersonation.reason);
  }

  const response = await fetch(`${API_BASE_URL}${endpoint}`, {
    ...options,
    headers,
  });

  // Handle 401 Unauthorized with token refresh
  if (response.status === 401 && !endpoint.includes('/staff/auth/')) {
    if (!isRefreshing) {
      isRefreshing = true;
      try {
        const refreshResponse = await fetch(`${API_BASE_URL}/staff/auth/refresh`, {
          method: 'POST',
          headers: {
            'Content-Type': 'application/json',
            ...(inMemoryAccessToken ? { Authorization: `Bearer ${inMemoryAccessToken}` } : {}),
          },
        });

        if (refreshResponse.ok) {
          const data: StaffLoginResponse = await refreshResponse.json();
          if (data.accessToken) {
            setAccessToken(data.accessToken);
            isRefreshing = false;
            onRefreshed(data.accessToken);
            // Retry original request
            return apiFetch<T>(endpoint, options);
          }
        }
      } catch (err) {
        console.error('Staff token refresh failed', err);
      }
      isRefreshing = false;
    } else {
      // Wait for refresh to complete
      return new Promise<T>((resolve) => {
        subscribeTokenRefresh((newToken: string) => {
          resolve(apiFetch<T>(endpoint, options));
        });
      });
    }

    setAccessToken(null);
    setRefreshToken(null);
    window.location.href = '/login';
    throw new Error('Staff session expired');
  }

  if (!response.ok) {
    let errorDetail = 'API Request Failed';
    try {
      const errorJson = await response.json();
      errorDetail = errorJson.detail || errorJson.title || errorJson.message || errorDetail;
    } catch {
      errorDetail = await response.text();
    }
    throw new Error(errorDetail);
  }

  if (response.status === 204) {
    return {} as T;
  }

  return response.json();
}

// ==========================================
// Staff Backoffice API Methods
// ==========================================

export const staffApi = {
  // Auth
  login: (email: string, passwordHash: string) =>
    apiFetch<StaffLoginResponse>('/staff/auth/login', {
      method: 'POST',
      body: JSON.stringify({ email, password: passwordHash }),
    }),

  verifyMfa: (mfaToken: string, code: string) =>
    apiFetch<StaffLoginResponse>('/staff/auth/mfa', {
      method: 'POST',
      body: JSON.stringify({ mfaToken, code }),
    }),

  getMe: () => apiFetch<StaffUser>('/staff/auth/me'),

  refresh: () => apiFetch<StaffLoginResponse>('/staff/auth/refresh', { method: 'POST' }),

  // Overview
  getOverview: () => apiFetch<OverviewMetrics>('/staff/overview'),

  // Tenants
  listTenants: () => apiFetch<Tenant[]>('/staff/tenants'),

  getTenant: (id: string) => apiFetch<TenantDetailResponse>(`/staff/tenants/${id}`),

  suspendTenant: (id: string, reason: string) =>
    apiFetch<{ message: string }>(`/staff/tenants/${id}/suspend`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),

  unsuspendTenant: (id: string, reason: string) =>
    apiFetch<{ message: string }>(`/staff/tenants/${id}/unsuspend`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),

  changeTenantPlan: (id: string, planId: string, reason: string) =>
    apiFetch<{ message: string }>(`/staff/tenants/${id}/plan`, {
      method: 'PUT',
      body: JSON.stringify({ planId, reason }),
    }),

  impersonateTenant: (tenantId: string, reason: string) =>
    apiFetch<{ token: string; tokenType: string; mode: string }>('/staff/impersonate', {
      method: 'POST',
      body: JSON.stringify({ targetTenantId: tenantId, reason }),
    }),

  // End-Users
  listTenantUsers: () => apiFetch<AppUser[]>('/staff/tenant-users'),

  toggleUserStatus: (userId: string) =>
    apiFetch<AppUser>(`/staff/tenant-users/${userId}/toggle-status`, { method: 'PUT' }),

  // Jobs & Pipeline DLQ
  listJobs: (status?: JobStatus, page: number = 0, size: number = 20) => {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (status) params.set('status', status);
    return apiFetch<{ content: VideoJob[]; totalElements: number; totalPages: number }>(`/staff/jobs?${params}`);
  },

  cancelJob: (jobId: string, reason: string) =>
    apiFetch<{ message: string }>(`/staff/jobs/${jobId}/cancel`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),

  getDlqRuns: () => apiFetch<JobStageRun[]>('/staff/pipeline/dlq'),

  retryDlqStage: (stageRunId: string) =>
    apiFetch<{ status: string; stageRunId: string }>(`/staff/pipeline/retry-stage/${stageRunId}`, {
      method: 'POST',
    }),

  // Moderation
  listFlaggedTenants: () => apiFetch<Tenant[]>('/staff/moderation/flagged-tenants'),

  resolveFlaggedTenant: (tenantId: string) =>
    apiFetch<{ message: string }>(`/staff/moderation/resolve-tenant/${tenantId}`, { method: 'POST' }),

  getModerationQueue: () => apiFetch<ModerationItem[]>('/staff/moderation/queue'),

  resolveModerationItem: (id: string, action: 'APPROVE' | 'BLOCK', notes?: string) =>
    apiFetch<ModerationItem>(`/staff/moderation/queue/${id}/resolve`, {
      method: 'POST',
      body: JSON.stringify({ action, notes }),
    }),

  // Providers & Failover
  getProvidersHealth: () => apiFetch<ProvidersHealthResponse>('/staff/providers/health'),

  toggleProviderFailover: (provider: string) =>
    apiFetch<{ message: string }>('/staff/providers/failover', {
      method: 'POST',
      body: JSON.stringify({ provider }),
    }),

  // YouTube GCP Quota
  getYouTubeQuota: () => apiFetch<YouTubeQuotaResponse>('/staff/youtube/quota'),

  // Payments & Revenue
  listPayments: (status?: PaymentOrderStatus, page: number = 0, size: number = 20) => {
    const params = new URLSearchParams({ page: String(page), size: String(size) });
    if (status) params.set('status', status);
    return apiFetch<{ content: PaymentOrder[]; totalElements: number; totalPages: number }>(
      `/staff/billing/payments?${params}`
    );
  },

  refundPayment: (paymentId: string, reason: string) =>
    apiFetch<PaymentOrder>(`/staff/billing/refund/${paymentId}`, {
      method: 'POST',
      body: JSON.stringify({ reason }),
    }),

  adjustCredits: (tenantId: string, delta: number, reason: string) =>
    apiFetch<PaymentOrder>('/staff/billing/adjust-credits', {
      method: 'POST',
      body: JSON.stringify({ tenantId, delta, reason }),
    }),

  getRevenueReport: () => apiFetch<RevenueReport>('/staff/billing/revenue'),

  // Plans & Promo Codes
  listPlans: () => apiFetch<SubscriptionPlan[]>('/staff/plans'),

  listPromoCodes: () => apiFetch<PromoCode[]>('/staff/promo-codes'),

  createPromoCode: (data: Partial<PromoCode>) =>
    apiFetch<PromoCode>('/staff/promo-codes', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  // Content Pages
  listContentPages: () => apiFetch<ContentPage[]>('/staff/content-pages'),

  updateContentPage: (id: string, data: Partial<ContentPage>) =>
    apiFetch<ContentPage>(`/staff/content-pages/${id}`, {
      method: 'PUT',
      body: JSON.stringify(data),
    }),

  // Announcements
  listAnnouncements: () => apiFetch<Announcement[]>('/staff/announcements'),

  createAnnouncement: (data: { title: string; message: string; type: string }) =>
    apiFetch<Announcement>('/staff/announcements', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  deleteAnnouncement: (id: string) =>
    apiFetch<{ message: string }>(`/staff/announcements/${id}`, { method: 'DELETE' }),

  // Feature Flags
  getFeatureFlags: () => apiFetch<Record<string, boolean>>('/staff/feature-flags'),

  updateFeatureFlag: (key: string, enabled: boolean) =>
    apiFetch<Record<string, boolean>>(`/staff/feature-flags/${key}`, {
      method: 'PUT',
      body: JSON.stringify({ enabled }),
    }),

  // Audit Logs
  getAuditLogs: (page: number = 0, size: number = 20) =>
    apiFetch<{ content: StaffAuditLog[]; totalElements: number; totalPages: number }>(
      `/staff/audit-logs?page=${page}&size=${size}`
    ),

  // System Settings
  getSystemSettings: () => apiFetch<SystemSettings>('/staff/system-settings'),

  updateSystemSettings: (settings: Partial<SystemSettings>) =>
    apiFetch<SystemSettings>('/staff/system-settings', {
      method: 'PUT',
      body: JSON.stringify(settings),
    }),

  // Staff Operators Directory
  listStaffUsers: () => apiFetch<StaffUser[]>('/staff/users'),

  createStaffUser: (data: { email: string; displayName: string; role: StaffRole; passwordHash: string }) =>
    apiFetch<StaffUser>('/staff/users', {
      method: 'POST',
      body: JSON.stringify(data),
    }),

  updateStaffRole: (id: string, role: StaffRole) =>
    apiFetch<StaffUser>(`/staff/users/${id}/role`, {
      method: 'PUT',
      body: JSON.stringify({ role }),
    }),

  updateStaffStatus: (id: string, status: StaffUserStatus) =>
    apiFetch<StaffUser>(`/staff/users/${id}/status`, {
      method: 'PUT',
      body: JSON.stringify({ status }),
    }),
};
