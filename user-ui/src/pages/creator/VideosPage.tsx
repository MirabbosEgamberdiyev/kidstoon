import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Search,
  Play,
  Download,
  PlusCircle,
  CheckCircle2,
  RotateCw,
  AlertCircle,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useTranslation } from '../../i18n';
import { apiClient } from '../../api/client';
import { PageResponse, VideoJobResponse } from '../../types/api';

export const VideosPage: React.FC = () => {
  const navigate = useNavigate();
  const { t, locale } = useTranslation();
  const dateLocale = locale === 'ru' ? 'ru-RU' : locale === 'en' ? 'en-US' : 'uz-UZ';
  const [search, setSearch] = useState('');
  const [filterFormat, setFilterFormat] = useState('all');
  const [jobs, setJobs] = useState<VideoJobResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    const loadJobs = async () => {
      setLoading(true);
      setError(null);
      try {
        const res = await apiClient<PageResponse<VideoJobResponse>>('/jobs?page=0&size=50');
        if (!active) return;
        setJobs(Array.isArray(res?.content) ? res.content : []);
      } catch (err: unknown) {
        if (!active) return;
        setError(err instanceof Error ? err.message : t('videos_load_error'));
      } finally {
        if (active) setLoading(false);
      }
    };
    void loadJobs();
    return () => {
      active = false;
    };
  }, []);

  const filtered = jobs.filter((job) => {
    const formats = job.requestedFormats || [];
    if (filterFormat !== 'all' && !formats.includes(filterFormat)) {
      return false;
    }
    if (search.trim() !== '') {
      return job.topic.toLowerCase().includes(search.toLowerCase());
    }
    return true;
  });

  const handleQuickDownload = async (jobId: string) => {
    try {
      const res = await apiClient<{ downloadUrl: string }>(`/jobs/${jobId}/download`);
      if (res.downloadUrl) {
        window.open(res.downloadUrl, '_blank', 'noopener,noreferrer');
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('videos_download_not_ready'));
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              {t('videos_title')}
            </h1>
            <p className="text-xs text-slate-500">
              {t('videos_subtitle')}
            </p>
          </div>

          <Link
            to="/app/create"
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-indigo-600 text-white font-bold text-xs shadow hover:bg-indigo-700 transition-colors"
          >
            <PlusCircle className="w-4 h-4" />
            <span>{t('videos_create_new')}</span>
          </Link>
        </div>

        {error && (
          <div
            role="alert"
            className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900 text-red-700 dark:text-red-300 text-xs flex items-center gap-2"
          >
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <div className="bg-white dark:bg-slate-900 rounded-2xl p-4 border border-slate-200 dark:border-slate-800 shadow-sm flex flex-wrap items-center justify-between gap-4">
          <div className="relative flex-1 max-w-sm">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              placeholder={t('videos_search_placeholder')}
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className="w-full pl-10 pr-4 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
          </div>

          <select
            value={filterFormat}
            onChange={(e) => setFilterFormat(e.target.value)}
            aria-label={t('videos_filter_aria')}
            className="text-xs font-semibold px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 cursor-pointer"
          >
            <option value="all">{t('videos_all_formats')}</option>
            <option value="LANDSCAPE_16_9">16:9 Landscape</option>
            <option value="SHORTS_9_16">9:16 Shorts</option>
            <option value="SQUARE_1_1">1:1 Square</option>
          </select>
        </div>

        {loading ? (
          <div className="py-16 text-center text-xs text-slate-400">{t('videos_loading')}</div>
        ) : filtered.length === 0 ? (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-12 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
            {t('videos_empty')}
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
            {filtered.map((job) => (
              <div
                key={job.id}
                className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-md transition-all flex flex-col justify-between"
              >
                <div>
                  <div
                    onClick={() => navigate(`/app/jobs/${job.id}`)}
                    className="h-36 bg-gradient-to-tr from-indigo-500 to-pink-600 p-4 relative flex flex-col justify-between text-white cursor-pointer group"
                  >
                    <div className="flex justify-between items-center text-[10px] font-bold">
                      <span className="px-2 py-0.5 rounded-md bg-black/40">
                        {(job.requestedFormats || []).join(', ')}
                      </span>
                      <span className="px-2 py-0.5 rounded-md bg-black/40">{job.language.toUpperCase()}</span>
                    </div>

                    <div className="w-11 h-11 rounded-full bg-white/20 flex items-center justify-center mx-auto text-white group-hover:scale-110 transition-transform">
                      <Play className="w-5 h-5 fill-current translate-x-0.5" />
                    </div>
                  </div>

                  <div className="p-4 space-y-1">
                    <h3
                      onClick={() => navigate(`/app/jobs/${job.id}`)}
                      className="font-bold text-sm text-slate-900 dark:text-white cursor-pointer hover:text-indigo-600 line-clamp-1"
                    >
                      {job.topic}
                    </h3>
                    <div className="flex items-center justify-between text-[11px] text-slate-400 pt-1">
                      <span>{new Date(job.createdAt).toLocaleDateString(dateLocale, { timeZone: 'Asia/Tashkent' })}</span>
                      {job.status === 'COMPLETED' ? (
                        <span className="text-emerald-500 font-bold flex items-center gap-1">
                          <CheckCircle2 className="w-3 h-3" /> {t('videos_status_ready')}
                        </span>
                      ) : job.status === 'FAILED' ? (
                        <span className="text-red-500 font-bold">{t('videos_status_failed')}</span>
                      ) : (
                        <span className="text-indigo-500 font-bold flex items-center gap-1">
                          <RotateCw className="w-3 h-3 animate-spin" /> {job.status}
                        </span>
                      )}
                    </div>
                  </div>
                </div>

                <div className="p-3 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between text-xs">
                  <Link
                    to={`/app/jobs/${job.id}`}
                    className="font-bold text-indigo-600 dark:text-indigo-400 hover:underline"
                  >
                    {t('videos_details')}
                  </Link>
                  <button
                    type="button"
                    onClick={() => void handleQuickDownload(job.id)}
                    className="p-1.5 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                    title={t('videos_download_title')}
                    aria-label={t('videos_download_aria')}
                  >
                    <Download className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}
      </div>
    </AppLayout>
  );
};
