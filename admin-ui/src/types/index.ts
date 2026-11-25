// Staff RBAC Roles
export type StaffRole = 'SUPERADMIN' | 'SUPPORT' | 'MODERATOR' | 'FINANCE';
export type StaffUserStatus = 'ACTIVE' | 'SUSPENDED';

export interface StaffUser {
  id: string;
  email: string;
  displayName: string;
  role: StaffRole;
  status: StaffUserStatus;
  mfaEnabled: boolean;
  createdAt?: string;
  lastLoginAt?: string;
}

export interface StaffLoginResponse {
  step: 'MFA_REQUIRED' | 'ENROLLMENT_REQUIRED' | 'AUTHENTICATED';
  mfaToken?: string;
  accessToken?: string;
  staff?: StaffUser;
  enrollmentRequired?: boolean;
  mustChangePassword?: boolean;
}

export interface StaffEnrollSetupResponse {
  qrCodeUri: string;
  secret: string;
  mustChangePassword: boolean;
}

export type TenantStatus = 'ACTIVE' | 'SUSPENDED' | 'DELETED';

export interface Tenant {
  id: string;
  name: string;
  slug: string;
  planId: string;
  status: TenantStatus;
  flaggedForReview?: boolean;
  violationStrikes?: number;
  createdAt: string;
  updatedAt?: string;
}

export interface TenantDetailResponse {
  tenant: Tenant;
  creditBalance: number;
  totalVideosCount: number;
  totalMembersCount: number;
}

export interface AppUser {
  id: string;
  email: string;
  displayName: string;
  role: string;
  locale: string;
  active: boolean;
  createdAt?: string;
}

export type JobStatus =
  | 'PENDING'
  | 'SCRIPT_READY'
  | 'CHARACTERS_READY'
  | 'MUSIC_READY'
  | 'IMAGES_READY'
  | 'CLIPS_READY'
  | 'RENDERED'
  | 'AWAITING_APPROVAL'
  | 'DISTRIBUTING'
  | 'COMPLETED'
  | 'PARTIALLY_COMPLETED'
  | 'FAILED'
  | 'CANCELLED';

export interface VideoJob {
  id: string;
  tenant?: { id: string; name: string };
  title: string;
  status: JobStatus;
  format: string;
  durationSeconds: number;
  priority: number;
  errorMessage?: string;
  createdAt: string;
  updatedAt?: string;
}

export interface JobStageRun {
  id: string;
  job: { id: string; title?: string };
  stage: string;
  status: 'PENDING' | 'RUNNING' | 'COMPLETED' | 'FAILED';
  attempt: number;
  errorMessage?: string;
  createdAt: string;
  updatedAt?: string;
}

export interface ModerationItem {
  id: string;
  type: 'TOPIC' | 'IMAGE_PROMPT' | 'SCRIPT' | 'CHANNEL';
  targetId: string;
  content: string;
  reason: string;
  status: 'PENDING' | 'APPROVED' | 'BLOCKED';
  createdAt: string;
  resolvedAt?: string;
  resolutionNotes?: string;
}

export interface ProviderHealth {
  provider: string;
  status: 'HEALTHY' | 'DEGRADED' | 'DOWN';
  circuitBreaker: 'CLOSED' | 'OPEN' | 'HALF_OPEN';
  costTodayUsd: number;
}

export interface ProvidersHealthResponse {
  llm: ProviderHealth;
  image: ProviderHealth;
  music: ProviderHealth;
  video: ProviderHealth;
  budgetGuard: {
    dailyLimitUsd: number;
    spentTodayUsd: number;
    budgetGuardExceeded: boolean;
  };
}

export interface YouTubeQuotaResponse {
  gcpProject: string;
  dailyQuotaLimit: number;
  quotaUsedEstimate: number;
  uploadsTodayCount: number;
  pacificResetTime: string;
  quotaHealth: string;
}

export type PaymentOrderStatus = 'PENDING' | 'WAITING_PAYMENT' | 'PERFORMED' | 'CANCELLED' | 'FAILED';

export interface PaymentOrder {
  id: string;
  tenantId?: string;
  tenantName?: string;
  provider: string;
  externalTransactionId?: string;
  amount: number;
  currency: string;
  creditsAmount?: number;
  status: PaymentOrderStatus;
  performTime?: string;
  createdAt: string;
}

export interface RevenueReport {
  totalUzs: number;
  totalUsd: number;
  totalCreditsPurchased: number;
  successfulOrdersCount: number;
}

export interface SubscriptionPlan {
  id: string;
  name: string;
  priceUzs: number;
  priceUsd: number;
  monthlyCredits: number;
  maxChannels: number;
  maxDailyUploads: number;
  watermark: boolean;
  features: string[];
}

export interface PromoCode {
  id: string;
  code: string;
  discountPercent: number;
  bonusCredits: number;
  maxUses: number;
  usedCount: number;
  active: boolean;
  expiresAt: string;
}

export interface ContentPage {
  id: string;
  title: string;
  slug: string;
  version: string;
  category: 'LEGAL' | 'HELP';
  updatedAt: string;
}

export interface Announcement {
  id: string;
  title: string;
  message: string;
  type: 'INFO' | 'WARNING' | 'ALERT';
  active: boolean;
  createdAt: string;
}

export interface StaffAuditLog {
  id: string;
  staffUser?: { id: string; email: string; displayName?: string };
  action: string;
  targetTenant?: { id: string; name: string };
  reason: string;
  ip: string;
  details?: string;
  createdAt: string;
}

export interface SystemSettings {
  maxJobDurationMinutes: number;
  autoCleanupDays: number;
  rateLimitPerMinute: number;
  defaultFreeCredits: number;
  maintenanceMode: boolean;
  logRetentionDays: number;
  allowStaffIpWhitelistOnly: boolean;
  allowedStaffIps: string;
}

export interface OverviewMetrics {
  totalUsers: number;
  totalTenants: number;
  activeTenants: number;
  suspendedTenants: number;
  jobsToday: number;
  jobsSuccessRate: number;
  totalRevenueUzs: number;
  totalRevenueUsd: number;
  providerSpendUsd: number;
  profitMarginPercent: number;
  pendingJobs: number;
  dlqCount: number;
}
