import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { OverviewMetrics, ProvidersHealthResponse, YouTubeQuotaResponse } from '../types';
import {
  Users,
  Building2,
  Film,
  TrendingUp,
  DollarSign,
  AlertOctagon,
  Cpu,
  Video,
  ArrowUpRight,
  ShieldAlert,
} from 'lucide-react';
import { Link } from 'react-router-dom';
import { useTranslation } from '../i18n';

export const OverviewPage: React.FC = () => {
  const { t, formatNumber, formatCurrency } = useTranslation();
  const [metrics, setMetrics] = useState<OverviewMetrics | null>(null);
  const [providers, setProviders] = useState<ProvidersHealthResponse | null>(null);
  const [youtube, setYouTube] = useState<YouTubeQuotaResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    const fetchData = async () => {
      try {
        const [m, p, y] = await Promise.all([
          staffApi.getOverview(),
          staffApi.getProvidersHealth(),
          staffApi.getYouTubeQuota(),
        ]);
        setMetrics(m);
        setProviders(p);
        setYouTube(y);
      } catch (err) {
        console.error('Failed to load overview data', err);
      } finally {
        setIsLoading(false);
      }
    };

    fetchData();
  }, []);

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-24 text-slate-500">
        <div className="w-8 h-8 border-2 border-indigo-500 border-t-transparent rounded-full animate-spin"></div>
      </div>
    );
  }

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-bold text-white tracking-tight">{t('overview.title')}</h1>
        <p className="text-sm text-slate-400 mt-1">
          {t('overview.subtitle')}
        </p>
      </div>

      {/* Primary KPI Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('overview.totalTenants')}</span>
            <Building2 className="w-4 h-4 text-indigo-400" />
          </div>
          <div className="mt-3 flex items-baseline space-x-2">
            <span className="text-3xl font-bold text-white">{metrics?.totalTenants ?? 0}</span>
            <span className="text-xs text-emerald-400 font-medium">{t('overview.activeCount', { count: metrics?.activeTenants ?? 0 })}</span>
          </div>
          <div className="mt-2 text-xs text-slate-500">
            {t('overview.suspendedCount', { count: metrics?.suspendedTenants ?? 0 })}
          </div>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('overview.endUsers')}</span>
            <Users className="w-4 h-4 text-sky-400" />
          </div>
          <div className="mt-3 flex items-baseline space-x-2">
            <span className="text-3xl font-bold text-white">{metrics?.totalUsers ?? 0}</span>
            <span className="text-xs text-slate-400 font-medium">{t('overview.registeredAccounts')}</span>
          </div>
          <div className="mt-2 text-xs text-slate-500">{t('overview.acrossTeams')}</div>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('overview.jobsToday')}</span>
            <Film className="w-4 h-4 text-amber-400" />
          </div>
          <div className="mt-3 flex items-baseline space-x-2">
            <span className="text-3xl font-bold text-white">{metrics?.jobsToday ?? 0}</span>
            <span className="text-xs text-emerald-400 font-medium">{t('overview.successRate', { rate: metrics?.jobsSuccessRate ?? 100 })}</span>
          </div>
          <div className="mt-2 text-xs text-slate-500">{t('overview.activeJobsInQueue', { count: metrics?.pendingJobs ?? 0 })}</div>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <div className="flex items-center justify-between">
            <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('overview.dlq')}</span>
            <AlertOctagon className="w-4 h-4 text-rose-400" />
          </div>
          <div className="mt-3 flex items-baseline space-x-2">
            <span className={`text-3xl font-bold ${(metrics?.dlqCount ?? 0) > 0 ? 'text-rose-400' : 'text-white'}`}>
              {metrics?.dlqCount ?? 0}
            </span>
            <span className="text-xs text-slate-400 font-medium">{t('overview.failedStages')}</span>
          </div>
          <div className="mt-2 text-xs text-slate-500">
            {(metrics?.dlqCount ?? 0) > 0 ? (
              <Link to="/jobs" className="text-rose-400 hover:underline flex items-center">
                <span>{t('overview.inspectDlq')}</span>
                <ArrowUpRight className="w-3 h-3 ml-0.5" />
              </Link>
            ) : (
              t('overview.allNormal')
            )}
          </div>
        </div>
      </div>

      {/* Unit Economics & Revenue */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6 lg:col-span-2">
          <div className="flex items-center justify-between border-b border-slate-800 pb-4">
            <div>
              <h2 className="text-base font-semibold text-white">{t('overview.economics')}</h2>
              <p className="text-xs text-slate-400">{t('overview.economicsDesc')}</p>
            </div>
            <TrendingUp className="w-5 h-5 text-emerald-400" />
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-6 mt-6">
            <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800">
              <span className="text-xs text-slate-400">{t('overview.grossRevenue')}</span>
              <div className="mt-1 text-xl font-bold text-emerald-400">
                {formatCurrency(Number(metrics?.totalRevenueUzs ?? 0), 'UZS', { maximumFractionDigits: 0 })}
              </div>
              <div className="text-xs text-slate-500 mt-1">
                + {formatCurrency(Number(metrics?.totalRevenueUsd ?? 0), 'USD')}
              </div>
            </div>

            <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800">
              <span className="text-xs text-slate-400">{t('overview.providerSpend')}</span>
              <div className="mt-1 text-xl font-bold text-amber-400">
                {formatCurrency(Number(metrics?.providerSpendUsd ?? 0), 'USD')}
              </div>
              <div className="text-xs text-slate-500 mt-1">Gemini, Imagen 3, Suno, Runway</div>
            </div>

            <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800">
              <span className="text-xs text-slate-400">{t('overview.margin')}</span>
              <div className="mt-1 text-xl font-bold text-indigo-400">
                {metrics?.profitMarginPercent ?? 78.4}%
              </div>
              <div className="text-xs text-emerald-400 mt-1">{t('overview.targetRange')}</div>
            </div>
          </div>
        </div>

        {/* YouTube Quota Health */}
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
          <div className="flex items-center justify-between border-b border-slate-800 pb-4">
            <div>
              <h2 className="text-base font-semibold text-white">{t('overview.youtubeQuota')}</h2>
              <p className="text-xs text-slate-400">{youtube?.gcpProject}</p>
            </div>
            <Video className="w-5 h-5 text-red-400" />
          </div>

          <div className="mt-6 space-y-4">
            <div>
              <div className="flex justify-between text-xs mb-1.5">
                <span className="text-slate-400">{t('overview.dailyQuotaUnits')}</span>
                <span className="font-semibold text-slate-200">
                  {formatNumber(youtube?.quotaUsedEstimate ?? 0)} / {formatNumber(youtube?.dailyQuotaLimit ?? 0)} (
                  {Math.round(((youtube?.quotaUsedEstimate ?? 0) / (youtube?.dailyQuotaLimit || 1)) * 100)}%)
                </span>
              </div>
              <div className="w-full bg-slate-800 h-2 rounded-full overflow-hidden">
                <div
                  className="bg-indigo-500 h-full rounded-full transition-all"
                  style={{
                    width: `${Math.min(
                      100,
                      Math.round(((youtube?.quotaUsedEstimate ?? 0) / (youtube?.dailyQuotaLimit || 1)) * 100)
                    )}%`,
                  }}
                ></div>
              </div>
            </div>

            <div className="pt-2 border-t border-slate-800/80 space-y-2 text-xs">
              <div className="flex justify-between text-slate-400">
                <span>{t('overview.uploadsToday')}</span>
                <span className="text-slate-200 font-medium">{youtube?.uploadsTodayCount}</span>
              </div>
              <div className="flex justify-between text-slate-400">
                <span>{t('overview.resetSchedule')}</span>
                <span className="text-slate-200 font-medium">{youtube?.pacificResetTime}</span>
              </div>
              <div className="flex justify-between text-slate-400">
                <span>{t('overview.quotaStatus')}</span>
                <span className="text-emerald-400 font-semibold">{youtube?.quotaHealth}</span>
              </div>
            </div>

            <Link
              to="/youtube"
              className="mt-3 block text-center py-2 bg-slate-800 hover:bg-slate-750 text-indigo-400 rounded-lg text-xs font-semibold transition"
            >
              {t('overview.viewQuota')}
            </Link>
          </div>
        </div>
      </div>

      {/* AI Providers Status Quick Grid */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center justify-between border-b border-slate-800 pb-4">
          <div>
            <h2 className="text-base font-semibold text-white">{t('overview.providersInfra')}</h2>
            <p className="text-xs text-slate-400">{t('overview.providersDesc')}</p>
          </div>
          <Cpu className="w-5 h-5 text-indigo-400" />
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 mt-6">
          {providers && (
            <>
              <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800 flex items-center justify-between">
                <div>
                  <span className="text-xs text-slate-400">{t('overview.llm')}</span>
                  <div className="text-sm font-bold text-white mt-0.5">{providers.llm.provider}</div>
                  <div className="text-[11px] text-slate-500 mt-1">{t('overview.spent', { amount: formatCurrency(Number(providers.llm.costTodayUsd), 'USD') })}</div>
                </div>
                <div className="text-right">
                  <span className="inline-block px-2 py-0.5 text-[10px] font-bold rounded bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                    {providers.llm.circuitBreaker}
                  </span>
                </div>
              </div>

              <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800 flex items-center justify-between">
                <div>
                  <span className="text-xs text-slate-400">{t('overview.images')}</span>
                  <div className="text-sm font-bold text-white mt-0.5">{providers.image.provider}</div>
                  <div className="text-[11px] text-slate-500 mt-1">{t('overview.spent', { amount: formatCurrency(Number(providers.image.costTodayUsd), 'USD') })}</div>
                </div>
                <div className="text-right">
                  <span className="inline-block px-2 py-0.5 text-[10px] font-bold rounded bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                    {providers.image.circuitBreaker}
                  </span>
                </div>
              </div>

              <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800 flex items-center justify-between">
                <div>
                  <span className="text-xs text-slate-400">{t('overview.music')}</span>
                  <div className="text-sm font-bold text-white mt-0.5">{providers.music.provider}</div>
                  <div className="text-[11px] text-slate-500 mt-1">{t('overview.spent', { amount: formatCurrency(Number(providers.music.costTodayUsd), 'USD') })}</div>
                </div>
                <div className="text-right">
                  <span className="inline-block px-2 py-0.5 text-[10px] font-bold rounded bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                    {providers.music.circuitBreaker}
                  </span>
                </div>
              </div>

              <div className="p-4 rounded-lg bg-slate-950/60 border border-slate-800 flex items-center justify-between">
                <div>
                  <span className="text-xs text-slate-400">{t('overview.video')}</span>
                  <div className="text-sm font-bold text-white mt-0.5">{providers.video.provider}</div>
                  <div className="text-[11px] text-slate-500 mt-1">{t('overview.spent', { amount: formatCurrency(Number(providers.video.costTodayUsd), 'USD') })}</div>
                </div>
                <div className="text-right">
                  <span className="inline-block px-2 py-0.5 text-[10px] font-bold rounded bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                    {providers.video.circuitBreaker}
                  </span>
                </div>
              </div>
            </>
          )}
        </div>
      </div>
    </div>
  );
};
