import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { VideoJob, JobStageRun, JobStatus } from '../types';
import { useTranslation } from '../i18n';
import type { TranslationKey } from '../i18n/translations';
import { Film, AlertOctagon, RotateCw, XCircle, Search, CheckCircle2, Clock, X } from 'lucide-react';

const STATUS_KEYS: Record<string, TranslationKey> = {
  PENDING: 'jobs.status.PENDING',
  RENDERED: 'jobs.status.RENDERED',
  COMPLETED: 'jobs.status.COMPLETED',
  FAILED: 'jobs.status.FAILED',
  CANCELLED: 'jobs.status.CANCELLED',
};

export const JobsQueuePage: React.FC = () => {
  const { t, formatTime } = useTranslation();
  const statusLabel = (s: string) => (STATUS_KEYS[s] ? t(STATUS_KEYS[s]) : s);
  const [activeTab, setActiveTab] = useState<'QUEUE' | 'DLQ'>('QUEUE');
  const [jobs, setJobs] = useState<VideoJob[]>([]);
  const [dlqRuns, setDlqRuns] = useState<JobStageRun[]>([]);
  const [statusFilter, setStatusFilter] = useState<JobStatus | ''>('');
  const [isLoading, setIsLoading] = useState(true);

  // Cancel Job modal state
  const [cancellingJob, setCancellingJob] = useState<VideoJob | null>(null);
  const [cancelReason, setCancelReason] = useState('');
  const [isCancelling, setIsCancelling] = useState(false);
  const [retryingId, setRetryingId] = useState<string | null>(null);

  const loadData = async () => {
    try {
      setIsLoading(true);
      if (activeTab === 'QUEUE') {
        const res = await staffApi.listJobs(statusFilter ? (statusFilter as JobStatus) : undefined);
        setJobs(res.content || []);
      } else {
        const runs = await staffApi.getDlqRuns();
        setDlqRuns(runs || []);
      }
    } catch (err) {
      console.error('Failed to load jobs/dlq', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [activeTab, statusFilter]);

  const handleCancelJob = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!cancellingJob || cancelReason.trim().length < 5) return;
    setIsCancelling(true);
    try {
      await staffApi.cancelJob(cancellingJob.id, cancelReason);
      setCancellingJob(null);
      setCancelReason('');
      await loadData();
    } catch (err) {
      console.error('Failed to cancel job', err);
    } finally {
      setIsCancelling(false);
    }
  };

  const handleRetryDlq = async (stageRunId: string) => {
    setRetryingId(stageRunId);
    try {
      await staffApi.retryDlqStage(stageRunId);
      await loadData();
    } catch (err) {
      console.error('Failed to retry stage', err);
    } finally {
      setRetryingId(null);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('jobs.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('jobs.subtitle')}
          </p>
        </div>

        <div className="flex bg-slate-900 border border-slate-800 p-1 rounded-xl">
          <button
            onClick={() => setActiveTab('QUEUE')}
            className={`flex items-center space-x-2 px-4 py-1.5 rounded-lg text-xs font-semibold transition ${
              activeTab === 'QUEUE'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <Film className="w-3.5 h-3.5" />
            <span>{t('jobs.tab.queue')}</span>
          </button>
          <button
            onClick={() => setActiveTab('DLQ')}
            className={`flex items-center space-x-2 px-4 py-1.5 rounded-lg text-xs font-semibold transition ${
              activeTab === 'DLQ'
                ? 'bg-rose-600 text-white shadow-sm'
                : 'text-slate-400 hover:text-slate-200'
            }`}
          >
            <AlertOctagon className="w-3.5 h-3.5" />
            <span>{t('jobs.tab.dlq', { count: dlqRuns.length })}</span>
          </button>
        </div>
      </div>

      {activeTab === 'QUEUE' ? (
        <div className="space-y-4">
          {/* Status filter bar */}
          <div className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex flex-wrap gap-2 items-center">
            <span className="text-xs uppercase font-semibold text-slate-400 mr-2">{t('jobs.filter.label')}</span>
            {['', 'PENDING', 'RENDERED', 'COMPLETED', 'FAILED', 'CANCELLED'].map((st) => (
              <button
                key={st}
                onClick={() => setStatusFilter(st as JobStatus)}
                className={`px-3 py-1 rounded-lg text-xs font-semibold transition ${
                  statusFilter === st
                    ? 'bg-indigo-600 text-white'
                    : 'bg-slate-950 text-slate-400 hover:text-slate-200 border border-slate-800'
                }`}
              >
                {st ? statusLabel(st) : t('common.all')}
              </button>
            ))}
          </div>

          <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm text-slate-300">
                <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
                  <tr>
                    <th className="px-6 py-3.5">{t('jobs.col.jobTitle')}</th>
                    <th className="px-6 py-3.5">{t('jobs.col.tenant')}</th>
                    <th className="px-6 py-3.5">{t('jobs.col.status')}</th>
                    <th className="px-6 py-3.5">{t('jobs.col.duration')}</th>
                    <th className="px-6 py-3.5">{t('jobs.col.created')}</th>
                    <th className="px-6 py-3.5 text-right">{t('jobs.col.actions')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/60">
                  {isLoading ? (
                    <tr>
                      <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                        {t('jobs.loading')}
                      </td>
                    </tr>
                  ) : jobs.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                        {t('jobs.empty')}
                      </td>
                    </tr>
                  ) : (
                    jobs.map((j) => (
                      <tr key={j.id} className="hover:bg-slate-850/40 transition">
                        <td className="px-6 py-4">
                          <div className="font-semibold text-white">{j.title || t('jobs.untitled')}</div>
                          <div className="text-xs text-slate-500 font-mono">{j.id.substring(0, 13)}...</div>
                        </td>
                        <td className="px-6 py-4">
                          <span className="text-xs text-slate-300 font-medium">
                            {j.tenant?.name || t('jobs.defaultTenant')}
                          </span>
                        </td>
                        <td className="px-6 py-4">
                          <span
                            className={`inline-flex items-center space-x-1.5 px-2 py-0.5 rounded-full text-xs font-semibold ${
                              j.status === 'COMPLETED'
                                ? 'bg-emerald-500/10 text-emerald-400 border border-emerald-500/20'
                                : j.status === 'FAILED'
                                ? 'bg-rose-500/10 text-rose-400 border border-rose-500/20'
                                : j.status === 'CANCELLED'
                                ? 'bg-slate-500/10 text-slate-400 border border-slate-500/20'
                                : 'bg-amber-500/10 text-amber-400 border border-amber-500/20 animate-pulse'
                            }`}
                          >
                            <span>{statusLabel(j.status)}</span>
                          </span>
                        </td>
                        <td className="px-6 py-4 text-xs text-slate-400">
                          {t('jobs.seconds', { count: j.durationSeconds || 60 })} ({j.format || '16:9'})
                        </td>
                        <td className="px-6 py-4 text-xs text-slate-400 font-mono">
                          {formatTime(j.createdAt, '')}
                        </td>
                        <td className="px-6 py-4 text-right">
                          {j.status !== 'COMPLETED' && j.status !== 'CANCELLED' && j.status !== 'FAILED' && (
                            <button
                              onClick={() => {
                                setCancellingJob(j);
                                setCancelReason('');
                              }}
                              className="px-2.5 py-1 bg-rose-500/10 hover:bg-rose-500/20 text-rose-400 border border-rose-500/30 rounded text-xs font-semibold transition"
                            >
                              {t('jobs.cancel')}
                            </button>
                          )}
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      ) : (
        /* Dead Letter Queue Tab */
        <div className="space-y-4">
          <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
            <div className="overflow-x-auto">
              <table className="w-full text-left text-sm text-slate-300">
                <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
                  <tr>
                    <th className="px-6 py-3.5">{t('jobs.dlq.col.stageRunId')}</th>
                    <th className="px-6 py-3.5">{t('jobs.dlq.col.jobId')}</th>
                    <th className="px-6 py-3.5">{t('jobs.dlq.col.stage')}</th>
                    <th className="px-6 py-3.5">{t('jobs.dlq.col.attempts')}</th>
                    <th className="px-6 py-3.5">{t('jobs.dlq.col.error')}</th>
                    <th className="px-6 py-3.5 text-right">{t('jobs.dlq.col.action')}</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-800/60">
                  {isLoading ? (
                    <tr>
                      <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                        {t('jobs.dlq.loading')}
                      </td>
                    </tr>
                  ) : dlqRuns.length === 0 ? (
                    <tr>
                      <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                        <CheckCircle2 className="w-8 h-8 text-emerald-400 mx-auto mb-2" />
                        <span>{t('jobs.dlq.empty')}</span>
                      </td>
                    </tr>
                  ) : (
                    dlqRuns.map((run) => (
                      <tr key={run.id} className="hover:bg-slate-850/40 transition">
                        <td className="px-6 py-4 font-mono text-xs text-indigo-400">
                          {run.id.substring(0, 12)}...
                        </td>
                        <td className="px-6 py-4 font-mono text-xs text-slate-300">
                          {run.job?.id ? `${run.job.id.substring(0, 12)}...` : t('jobs.dlq.na')}
                        </td>
                        <td className="px-6 py-4">
                          <span className="px-2 py-0.5 rounded text-xs font-bold uppercase bg-slate-800 text-amber-300 border border-slate-700">
                            {run.stage}
                          </span>
                        </td>
                        <td className="px-6 py-4 text-xs text-slate-400 font-semibold">
                          {t('jobs.dlq.attempt', { attempt: run.attempt })}
                        </td>
                        <td className="px-6 py-4 text-xs text-rose-400 max-w-xs truncate">
                          {run.errorMessage || t('jobs.dlq.defaultError')}
                        </td>
                        <td className="px-6 py-4 text-right">
                          <button
                            onClick={() => handleRetryDlq(run.id)}
                            disabled={retryingId === run.id}
                            className="inline-flex items-center space-x-1.5 px-3 py-1 bg-indigo-600 hover:bg-indigo-500 text-white rounded-lg text-xs font-semibold transition disabled:opacity-50"
                          >
                            <RotateCw className={`w-3.5 h-3.5 ${retryingId === run.id ? 'animate-spin' : ''}`} />
                            <span>{t('jobs.dlq.retry')}</span>
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* Cancel Job Modal */}
      {cancellingJob && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setCancellingJob(null)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleCancelJob} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('jobs.modal.title')}</h3>
              <p className="text-xs text-slate-400">
                {t('jobs.modal.halting', { name: cancellingJob.title || cancellingJob.id })}
              </p>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('jobs.modal.reasonLabel')}
                </label>
                <textarea
                  required
                  minLength={5}
                  rows={3}
                  placeholder={t('jobs.modal.reasonPlaceholder')}
                  value={cancelReason}
                  onChange={(e) => setCancelReason(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100 placeholder-slate-600 focus:outline-none focus:border-indigo-500"
                ></textarea>
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setCancellingJob(null)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.close')}
                </button>
                <button
                  type="submit"
                  disabled={isCancelling || cancelReason.trim().length < 5}
                  className="flex-1 bg-rose-600 hover:bg-rose-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isCancelling ? t('jobs.modal.cancelling') : t('jobs.modal.confirm')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
