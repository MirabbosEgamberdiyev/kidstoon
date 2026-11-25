export type VideoFormat = 'LANDSCAPE_16_9' | 'SHORTS_9_16' | 'SQUARE_1_1';
export type PublishMode = 'REQUIRE_APPROVAL' | 'AUTO_PUBLISH' | 'SCHEDULE';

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
  | 'FAILED'
  | 'CANCELLED'
  | 'MODERATION_BLOCKED';

export type StageType =
  | 'SCRIPT'
  | 'CHARACTERS'
  | 'MUSIC'
  | 'IMAGES'
  | 'CLIPS'
  | 'RENDER'
  | 'DISTRIBUTION';

export type StageStatus = 'PENDING' | 'RUNNING' | 'SUCCESS' | 'FAILED' | 'SKIPPED';

export type AssetType =
  | 'CHARACTER_SHEET'
  | 'MUSIC'
  | 'SCENE_IMAGE'
  | 'SCENE_CLIP'
  | 'SUBTITLE'
  | 'RENDER'
  | 'THUMBNAIL';

export type DistributionStatus =
  | 'PLANNED'
  | 'QUEUED'
  | 'UPLOADING'
  | 'UPLOADED'
  | 'SCHEDULED'
  | 'PUBLISHED'
  | 'FAILED';

export interface VideoJobResponse {
  id: string;
  topic: string;
  language: string;
  status: JobStatus;
  currentStage: StageType | null;
  publishMode: PublishMode;
  requestedFormats: string[];
  costUsd?: number;
  budgetLimitUsd?: number;
  creditsReserved?: number;
  creditsCharged?: number;
  moderationReason?: string | null;
  scriptApproved: boolean;
  priority: number;
  requiresScriptReview: boolean;
  errorCode?: string | null;
  errorMessage?: string | null;
  createdAt: string;
  updatedAt?: string;
}

export interface StageRunResponse {
  id: string;
  stage: StageType;
  status: StageStatus;
  attempt: number;
  durationMs?: number | null;
  errorMessage?: string | null;
  startedAt?: string | null;
  finishedAt?: string | null;
}

export interface AssetResponse {
  id: string;
  type: AssetType;
  sceneIndex?: number | null;
  format?: VideoFormat | null;
  language?: string | null;
  mime?: string | null;
  sizeBytes?: number | null;
  s3Key: string;
  presignedUrl?: string | null;
  createdAt?: string;
}

export interface DistributionTargetResponse {
  id: string;
  channelId: string;
  channelTitle: string;
  format: VideoFormat;
  language: string;
  title: string;
  description?: string | null;
  privacyStatus: string;
  publishAt?: string | null;
  status: DistributionStatus;
  youtubeVideoId?: string | null;
  bytesUploaded?: number | null;
  lastError?: string | null;
}

export interface JobDetailResponse {
  job: VideoJobResponse;
  scriptJson: string | null;
  stages: StageRunResponse[];
  assets: AssetResponse[];
  distributionTargets: DistributionTargetResponse[];
}

export interface ParsedScriptScene {
  sceneIndex: number;
  title?: string;
  narration?: string;
  lyricLines?: string[];
  visualPromptEn?: string;
  durationSec?: number;
  startSec?: number;
  endSec?: number;
}

export interface ParsedScriptPayload {
  title?: string;
  narration?: string;
  lyrics?: string;
  songLyrics?: string;
  scenes?: ParsedScriptScene[];
  [key: string]: unknown;
}

export interface PageResponse<T> {
  content: T[];
  totalElements: number;
  totalPages: number;
  number: number;
  size: number;
}

export interface SseTicketResponse {
  ticket: string;
  jobId: string;
  expiresAt: string;
}

export interface JobStatusSseEvent {
  jobId: string;
  previousStatus?: JobStatus;
  newStatus: JobStatus;
  currentStage?: StageType;
  message?: string;
  progressPercent?: number;
}

export interface CharacterResponse {
  id: string;
  seriesId?: string | null;
  seriesTitle?: string | null;
  name: string;
  visualDescriptionEn: string;
  referenceAssetId?: string | null;
  referenceAssetUrl?: string | null;
  seed?: number | null;
  createdAt?: string;
}

export interface SeriesResponse {
  id: string;
  name: string;
  description?: string | null;
}

export interface YouTubeChannelResponse {
  id: string;
  accountId: string;
  channelId: string;
  title: string;
  handle?: string | null;
  defaultLanguage: string;
  defaultPrivacy: string;
  madeForKidsDefault: boolean;
  verifiedForCustomThumbnails: boolean;
  active: boolean;
  timezone?: string | null;
  tagsDefault?: string[];
  descriptionFooter?: string | null;
}

export interface YouTubeAccountResponse {
  id: string;
  googleSubject: string;
  email: string;
  displayName?: string | null;
  tokenStatus: string;
  createdAt?: string;
}

export interface CreditBalanceResponse {
  tenantId: string;
  balance: number;
  lifetimeGranted: number;
  lifetimeSpent: number;
  lastGrantAt?: string | null;
}

export interface CreditLedgerResponse {
  id: string;
  delta: number;
  balanceAfter: number;
  reason: string;
  jobId?: string | null;
  paymentId?: string | null;
  description?: string | null;
  createdAt: string;
}

export interface PlanResponse {
  id: string;
  code: string;
  nameUz: string;
  nameRu: string;
  nameEn: string;
  monthlyPriceUzs: number;
  monthlyPriceUsd: number;
  monthlyCredits: number;
  maxChannels: number;
  maxParallelJobs: number;
  maxVideoSeconds: number;
  allowedFormats: string[];
  priority: number;
  active: boolean;
}

export interface CheckoutResponse {
  orderId: string;
  provider: string;
  amount: number;
  currency: string;
  creditsAmount: number;
  checkoutUrl: string;
}

export interface RedeemPromoResponse {
  success: boolean;
  creditsGranted: number;
  newBalance: number;
  message: string;
}

export interface InvoiceResponse {
  id: string;
  invoiceNumber: string;
  amount: number;
  currency: string;
  status: string;
  recipientName?: string | null;
  recipientTaxId?: string | null;
  fiscalReceiptUrl?: string | null;
  paidAt?: string | null;
}

export interface TenantMemberDto {
  id: string;
  userId: string;
  email: string;
  displayName: string;
  role: string;
  status: string;
  createdAt: string;
}

export interface ChannelAnalyticsResponse {
  channelId: string;
  channelTitle: string;
  totalViews: number;
  totalWatchTimeMinutes: number;
  totalSubscribersGained: number;
  dailyMetrics: Array<{
    date: string;
    youtubeVideoId?: string | null;
    views: number;
    watchTimeMinutes: number;
    avgViewDurationSec?: number | null;
    subscribersGained: number;
    likes: number;
  }>;
}

export interface ApiKeyResponse {
  id: string;
  name: string;
  keyPrefix: string;
  scopes?: string | null;
  revoked: boolean;
  lastUsedAt?: string | null;
  expiresAt?: string | null;
  createdAt: string;
}

export interface ApiKeyCreatedResponse {
  id: string;
  name: string;
  rawKey: string;
  keyPrefix: string;
  scopes?: string | null;
  expiresAt?: string | null;
  createdAt: string;
}

export interface WebhookResponse {
  id: string;
  url: string;
  secret?: string | null;
  events: string;
  active: boolean;
  createdAt: string;
}

export interface MfaSetupResponse {
  secret: string;
  qrCodeUri: string;
  recoveryCodes: string[];
}
