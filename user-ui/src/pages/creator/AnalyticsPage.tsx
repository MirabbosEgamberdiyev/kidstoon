import React, { useEffect, useState } from 'react';
import { TrendingUp, Eye, ThumbsUp, AlertCircle, RefreshCw } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useTranslation } from '../../i18n';
import { apiClient } from '../../api/client';
import { ChannelAnalyticsResponse, YouTubeChannelResponse } from '../../types/api';

export const AnalyticsPage: React.FC = () => {
  const { t, locale } = useTranslation();
  const dateLocale = locale === 'ru' ? 'ru-RU' : locale === 'en' ? 'en-US' : 'uz-UZ';
  const [channels, setChannels] = useState<YouTubeChannelResponse[]>([]);
  const [selectedChannelId, setSelectedChannelId] = useState<string>('');
  const [analytics, setAnalytics] = useState<ChannelAnalyticsResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [syncing, setSyncing] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const loadChannels = async () => {
      setLoading(true);
      setError(null);
      try {
        const list = await apiClient<YouTubeChannelResponse[]>('/youtube/channels');
        if (!active) return;
        const arr = Array.isArray(list) ? list : [];
        setChannels(arr);
        if (arr.length > 0) {
          setSelectedChannelId(arr[0].id);
        } else {
          setLoading(false);
        }
      } catch (err: unknown) {
        if (!active) return;
        setError(err instanceof Error ? err.message : t('ana_channels_load_error'));
        setLoading(false);
      }
    };
    void loadChannels();
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (!selectedChannelId) return;
    let active = true;
    const loadAnalytics = async () => {
      setLoading(true);
      setError(null);
      try {
        const data = await apiClient<ChannelAnalyticsResponse>(`/analytics/channel/${selectedChannelId}`);
        if (!active) return;
        setAnalytics(data);
      } catch (err: unknown) {
        if (!active) return;
        setError(err instanceof Error ? err.message : t('ana_load_error'));
      } finally {
        if (active) setLoading(false);
      }
    };
    void loadAnalytics();
    return () => {
      active = false;
    };
  }, [selectedChannelId]);

  const handleSync = async () => {
    if (!selectedChannelId) return;
    setSyncing(true);
    setError(null);
    try {
      await apiClient(`/analytics/channel/${selectedChannelId}/sync`, { method: 'POST' });
      const data = await apiClient<ChannelAnalyticsResponse>(`/analytics/channel/${selectedChannelId}`);
      setAnalytics(data);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('ana_sync_error'));
    } finally {
      setSyncing(false);
    }
  };

  const totalLikes = (analytics?.dailyMetrics || []).reduce((acc, m) => acc + (m.likes || 0), 0);

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              {t('ana_title')}
            </h1>
            <p className="text-xs text-slate-500">
              {t('ana_subtitle')}
            </p>
          </div>

          {channels.length > 0 && (
            <div className="flex items-center gap-2">
              <select
                value={selectedChannelId}
                onChange={(e) => setSelectedChannelId(e.target.value)}
                aria-label={t('ana_select_channel')}
                className="text-xs font-semibold px-3 py-2 rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700"
              >
                {channels.map((ch) => (
                  <option key={ch.id} value={ch.id}>
                    {ch.title}
                  </option>
                ))}
              </select>
              <button
                type="button"
                onClick={() => void handleSync()}
                disabled={syncing}
                className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-indigo-600 text-white text-xs font-bold hover:bg-indigo-700 disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${syncing ? 'animate-spin' : ''}`} />
                <span>{t('ana_sync')}</span>
              </button>
            </div>
          )}
        </div>

        {error && (
          <div role="alert" className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 text-red-700 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <div className="py-12 text-center text-xs text-slate-400">{t('ana_loading')}</div>
        ) : channels.length === 0 ? (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-10 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
            {t('ana_connect_first')}
          </div>
        ) : (
          <div className="grid grid-cols-1 sm:grid-cols-3 gap-6">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm">
              <div className="flex items-center justify-between text-xs font-bold text-slate-400 uppercase">
                <span>{t('ana_total_views')}</span>
                <Eye className="w-4 h-4 text-indigo-500" />
              </div>
              <div className="text-3xl font-black text-slate-900 dark:text-white mt-2">
                {(analytics?.totalViews ?? 0).toLocaleString(dateLocale)}
              </div>
            </div>

            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm">
              <div className="flex items-center justify-between text-xs font-bold text-slate-400 uppercase">
                <span>{t('ana_watch_time')}</span>
                <TrendingUp className="w-4 h-4 text-pink-500" />
              </div>
              <div className="text-3xl font-black text-slate-900 dark:text-white mt-2">
                {Number(analytics?.totalWatchTimeMinutes ?? 0).toLocaleString(dateLocale)}
              </div>
            </div>

            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm">
              <div className="flex items-center justify-between text-xs font-bold text-slate-400 uppercase">
                <span>{t('ana_likes_subs')}</span>
                <ThumbsUp className="w-4 h-4 text-amber-500" />
              </div>
              <div className="text-3xl font-black text-slate-900 dark:text-white mt-2">
                {totalLikes.toLocaleString(dateLocale)} / +{analytics?.totalSubscribersGained ?? 0}
              </div>
            </div>
          </div>
        )}

        <div className="p-6 rounded-3xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 text-xs text-amber-900 dark:text-amber-200 leading-relaxed space-y-1">
          <div className="font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 text-amber-600 dark:text-amber-400" />
            <span>{t('ana_coppa_title')}</span>
          </div>
          <p>
            {t('ana_coppa_text')}
          </p>
        </div>
      </div>
    </AppLayout>
  );
};
