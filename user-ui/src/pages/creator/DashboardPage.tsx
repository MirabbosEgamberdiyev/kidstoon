import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Sparkles,
  PlusCircle,
  Film,
  Youtube,
  CreditCard,
  CheckCircle2,
  Clock,
  AlertCircle,
  ArrowRight,
  ShieldCheck,
  Play,
  RotateCw,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useTranslation } from '../../i18n';
import { useAuth } from '../../context/AuthContext';
import { apiClient } from '../../api/client';
import {
  CreditBalanceResponse,
  PageResponse,
  VideoJobResponse,
  YouTubeChannelResponse,
} from '../../types/api';

export const DashboardPage: React.FC = () => {
  const { user } = useAuth();
  const { t, locale } = useTranslation();
  const dateLocale = locale === 'ru' ? 'ru-RU' : locale === 'en' ? 'en-US' : 'uz-UZ';
  const navigate = useNavigate();

  const [recentJobs, setRecentJobs] = useState<VideoJobResponse[]>([]);
  const [totalJobs, setTotalJobs] = useState(0);
  const [creditBalance, setCreditBalance] = useState<number | null>(null);
  const [channelsCount, setChannelsCount] = useState<number>(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const loadDashboard = async () => {
      setLoading(true);
      setError(null);
      try {
        const [jobsPage, balanceRes, channelsRes] = await Promise.all([
          apiClient<PageResponse<VideoJobResponse>>('/jobs?page=0&size=5'),
          apiClient<CreditBalanceResponse>('/billing/balance'),
          apiClient<YouTubeChannelResponse[]>('/youtube/channels'),
        ]);
        if (!active) return;
        setRecentJobs(Array.isArray(jobsPage?.content) ? jobsPage.content : []);
        setTotalJobs(typeof jobsPage?.totalElements === 'number' ? jobsPage.totalElements : 0);
        setCreditBalance(balanceRes?.balance ?? 0);
        setChannelsCount(Array.isArray(channelsRes) ? channelsRes.filter((c) => c.active).length : 0);
      } catch (err: unknown) {
        if (!active) return;
        setError(err instanceof Error ? err.message : t('dash_load_error'));
      } finally {
        if (active) setLoading(false);
      }
    };
    void loadDashboard();
    return () => {
      active = false;
    };
  }, []);

  const onboardingSteps = [
    { id: 1, title: t('dash_step_email'), done: user?.emailVerified ?? false, link: '/app/settings' },
    { id: 2, title: t('dash_step_channel'), done: channelsCount > 0, link: '/app/channels' },
    { id: 3, title: t('dash_step_first_cartoon'), done: totalJobs > 0, link: '/app/create' },
    { id: 4, title: t('dash_step_2fa'), done: user?.mfaEnabled ?? false, link: '/app/settings' },
  ];
  const completedStepsCount = onboardingSteps.filter((s) => s.done).length;

  const activeJobsCount = recentJobs.filter(
    (j) => !['COMPLETED', 'FAILED', 'CANCELLED', 'MODERATION_BLOCKED'].includes(j.status)
  ).length;
  const completedJobsCount = recentJobs.filter((j) => j.status === 'COMPLETED').length;

  const getStatusBadge = (status: string) => {
    switch (status) {
      case 'COMPLETED':
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400 flex items-center gap-1">
            <CheckCircle2 className="w-3 h-3" /> {t('dash_status_ready')}
          </span>
        );
      case 'FAILED':
      case 'CANCELLED':
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-red-100 dark:bg-red-950 text-red-700 dark:text-red-400 flex items-center gap-1">
            <AlertCircle className="w-3 h-3" /> {status === 'FAILED' ? t('dash_status_failed') : t('dash_status_cancelled')}
          </span>
        );
      case 'SCRIPT_READY':
      case 'AWAITING_APPROVAL':
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-amber-100 dark:bg-amber-950 text-amber-700 dark:text-amber-400 flex items-center gap-1">
            <Clock className="w-3 h-3" /> {t('dash_status_awaiting')}
          </span>
        );
      default:
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-indigo-100 dark:bg-indigo-950 text-indigo-700 dark:text-indigo-400 flex items-center gap-1">
            <RotateCw className="w-3 h-3 animate-spin" /> {status}
          </span>
        );
    }
  };

  return (
    <AppLayout>
      <div className="space-y-8">
        {error && (
          <div
            role="alert"
            className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900 text-red-700 dark:text-red-300 text-xs flex items-center gap-2"
          >
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {completedStepsCount < onboardingSteps.length && (
          <div className="bg-gradient-to-r from-indigo-500 via-purple-600 to-pink-500 rounded-3xl p-6 sm:p-8 text-white shadow-xl">
            <div className="max-w-2xl space-y-3">
              <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/20 backdrop-blur-md text-xs font-bold">
                <Sparkles className="w-3.5 h-3.5 text-amber-300" />
                <span>
                  {t('dash_getting_started')} ({completedStepsCount}/{onboardingSteps.length})
                </span>
              </div>
              <h2 className="text-xl sm:text-2xl font-black">
                {t('dash_welcome')} {user?.displayName}!
              </h2>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2">
                {onboardingSteps.map((step) => (
                  <Link
                    key={step.id}
                    to={step.link}
                    className={`flex items-center justify-between p-3 rounded-2xl backdrop-blur-sm transition-all ${
                      step.done
                        ? 'bg-white/20 text-white line-through opacity-80'
                        : 'bg-white text-slate-900 font-bold hover:scale-[1.02] shadow-md'
                    }`}
                  >
                    <div className="flex items-center gap-2 text-xs">
                      <CheckCircle2
                        className={`w-4 h-4 ${step.done ? 'text-emerald-300' : 'text-indigo-600'}`}
                      />
                      <span>{step.title}</span>
                    </div>
                    {!step.done && <ArrowRight className="w-3.5 h-3.5 text-indigo-600" />}
                  </Link>
                ))}
              </div>
            </div>
          </div>
        )}

        {/* Quick Metrics Bar */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">{t('dash_metric_credits')}</div>
              <div className="text-2xl sm:text-3xl font-black text-indigo-600 dark:text-indigo-400 mt-1">
                {loading ? '—' : creditBalance ?? 0}
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 flex items-center justify-center">
              <CreditCard className="w-6 h-6" />
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">{t('dash_metric_active')}</div>
              <div className="text-2xl sm:text-3xl font-black text-pink-600 dark:text-pink-400 mt-1">
                {loading ? '—' : activeJobsCount}
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-pink-50 dark:bg-pink-950 text-pink-600 dark:text-pink-400 flex items-center justify-center">
              <Film className="w-6 h-6" />
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">{t('dash_metric_ready')}</div>
              <div className="text-2xl sm:text-3xl font-black text-emerald-600 dark:text-emerald-400 mt-1">
                {loading ? '—' : completedJobsCount}
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-emerald-50 dark:bg-emerald-950 text-emerald-600 dark:text-emerald-400 flex items-center justify-center">
              <Youtube className="w-6 h-6" />
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">{t('dash_metric_channels')}</div>
              <div className="text-2xl sm:text-3xl font-black text-amber-500 mt-1">
                {loading ? '—' : `${channelsCount} ${t('dash_count_suffix')}`}
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-amber-50 dark:bg-amber-950 text-amber-500 flex items-center justify-center">
              <ShieldCheck className="w-6 h-6" />
            </div>
          </div>
        </div>

        {/* Quick Launch Banner */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col md:flex-row items-center justify-between gap-6">
          <div className="space-y-2 text-center md:text-left">
            <h3 className="text-xl font-black text-slate-900 dark:text-white">
              {t('dash_banner_title')}
            </h3>
            <p className="text-xs sm:text-sm text-slate-500 max-w-xl">
              {t('dash_banner_desc')}
            </p>
          </div>
          <Link
            to="/app/create"
            className="flex items-center gap-2 px-8 py-3.5 rounded-2xl bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white font-extrabold text-sm shadow-lg"
          >
            <PlusCircle className="w-5 h-5" />
            <span>{t('dash_create_cartoon')}</span>
          </Link>
        </div>

        {/* Recent Jobs Table */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
          <div className="p-6 border-b border-slate-100 dark:border-slate-800 flex items-center justify-between">
            <h3 className="font-extrabold text-base text-slate-900 dark:text-white">
              {t('dash_recent_jobs')}
            </h3>
            <Link
              to="/app/videos"
              className="text-xs font-bold text-indigo-600 dark:text-indigo-400 hover:underline flex items-center gap-1"
            >
              <span>{t('dash_view_all')}</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          </div>

          {loading ? (
            <div className="p-10 text-center text-xs text-slate-400">{t('dash_loading')}</div>
          ) : recentJobs.length === 0 ? (
            <div className="p-10 text-center text-xs text-slate-400">
              {t('dash_no_jobs')}
            </div>
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {recentJobs.map((job) => (
                <div
                  key={job.id}
                  onClick={() => navigate(`/app/jobs/${job.id}`)}
                  className="p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4 hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors cursor-pointer"
                >
                  <div className="flex items-start gap-4">
                    <div className="w-14 h-10 rounded-xl bg-slate-100 dark:bg-slate-800 flex items-center justify-center text-indigo-600 dark:text-indigo-400 flex-shrink-0">
                      <Play className="w-4 h-4 fill-current" />
                    </div>
                    <div>
                      <h4 className="font-bold text-sm text-slate-900 dark:text-white">{job.topic}</h4>
                      <div className="text-xs text-slate-400 mt-0.5">
                        {(job.requestedFormats || []).join(', ')} • {job.language.toUpperCase()} •{' '}
                        {new Date(job.createdAt).toLocaleString(dateLocale, { timeZone: 'Asia/Tashkent' })}
                      </div>
                    </div>
                  </div>
                  <div className="flex items-center gap-3">{getStatusBadge(job.status)}</div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </AppLayout>
  );
};
