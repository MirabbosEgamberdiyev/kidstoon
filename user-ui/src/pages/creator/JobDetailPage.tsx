import React, { useState, useEffect, useCallback } from 'react';
import { useParams, Link } from 'react-router-dom';
import {
  ArrowLeft,
  CheckCircle2,
  RotateCw,
  AlertCircle,
  Download,
  Edit3,
  Check,
  RefreshCw,
  Tv,
  Film,
  XCircle,
  Radio,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { apiClient } from '../../api/client';
import {
  JobDetailResponse,
  JobStatusSseEvent,
  ParsedScriptPayload,
  ParsedScriptScene,
} from '../../types/api';
import { computeProgressFromJob, useJobProgressEvents } from '../../hooks/useJobProgress';
import { useTranslation } from '../../i18n';
import type { creator_c } from '../../i18n/creator/group-c';

type CKey = keyof (typeof creator_c)['uz'];

const JOB_STATUS_KEYS: Record<string, CKey> = {
  PENDING: 'job_st_pending',
  SCRIPT_READY: 'job_st_script_ready',
  CHARACTERS_READY: 'job_st_characters_ready',
  MUSIC_READY: 'job_st_music_ready',
  IMAGES_READY: 'job_st_images_ready',
  CLIPS_READY: 'job_st_clips_ready',
  RENDERED: 'job_st_rendered',
  AWAITING_APPROVAL: 'job_st_awaiting_approval',
  DISTRIBUTING: 'job_st_distributing',
  COMPLETED: 'job_st_completed',
  FAILED: 'job_st_failed',
  CANCELLED: 'job_st_cancelled',
  MODERATION_BLOCKED: 'job_st_moderation_blocked',
};

const JOB_STAGE_KEYS: Record<string, CKey> = {
  SCRIPT: 'job_stage_name_script',
  CHARACTERS: 'job_stage_name_characters',
  MUSIC: 'job_stage_name_music',
  IMAGES: 'job_stage_name_images',
  CLIPS: 'job_stage_name_clips',
  RENDER: 'job_stage_name_render',
  DISTRIBUTION: 'job_stage_name_distribution',
};

const DIST_STATUS_KEYS: Record<string, CKey> = {
  PLANNED: 'job_dist_planned',
  QUEUED: 'job_dist_queued',
  UPLOADING: 'job_dist_uploading',
  UPLOADED: 'job_dist_uploaded',
  SCHEDULED: 'job_dist_scheduled',
  PUBLISHED: 'job_dist_published',
  FAILED: 'job_dist_failed',
};

function parseScriptJson(raw: string | null): ParsedScriptPayload {
  if (!raw) return {};
  try {
    return JSON.parse(raw) as ParsedScriptPayload;
  } catch {
    return { narration: raw };
  }
}

export const JobDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();
  const { t } = useTranslation();

  const [detail, setDetail] = useState<JobDetailResponse | null>(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [actionError, setActionError] = useState<string | null>(null);
  const [liveProgressOverride, setLiveProgressOverride] = useState<number | null>(null);
  const [activeTab, setActiveTab] = useState<'script' | 'scenes' | 'preview' | 'youtube'>('script');

  // Script editing state
  const [parsedScript, setParsedScript] = useState<ParsedScriptPayload>({});
  const [scriptNarration, setScriptNarration] = useState('');
  const [songLyrics, setSongLyrics] = useState('');
  const [scriptSaved, setScriptSaved] = useState(false);
  const [savingScript, setSavingScript] = useState(false);
  const [approving, setApproving] = useState(false);
  const [mutatingJob, setMutatingJob] = useState(false);
  const [regeneratingSceneIndex, setRegeneratingSceneIndex] = useState<number | null>(null);

  const loadJobDetail = useCallback(async (silent = false) => {
    if (!id) return;
    if (!silent) {
      setLoading(true);
    }
    try {
      const data = await apiClient<JobDetailResponse>(`/jobs/${id}`);
      setDetail(data);
      setError(null);
      const parsed = parseScriptJson(data.scriptJson);
      setParsedScript(parsed);
      setScriptNarration(typeof parsed.narration === 'string' ? parsed.narration : '');
      const lyricsText =
        typeof parsed.lyrics === 'string'
          ? parsed.lyrics
          : typeof parsed.songLyrics === 'string'
            ? parsed.songLyrics
            : '';
      setSongLyrics(lyricsText);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('job_load_failed'));
    } finally {
      if (!silent) {
        setLoading(false);
      }
    }
  }, [id]);

  useEffect(() => {
    void loadJobDetail(false);
  }, [loadJobDetail]);

  const handleSseEvent = useCallback(
    (ev: JobStatusSseEvent) => {
      if (typeof ev.progressPercent === 'number') {
        setLiveProgressOverride(ev.progressPercent);
      }
      setDetail((prev) =>
        prev
          ? {
              ...prev,
              job: {
                ...prev.job,
                status: ev.newStatus ?? prev.job.status,
                currentStage: ev.currentStage ?? prev.job.currentStage,
              },
            }
          : prev
      );
      void loadJobDetail(true);
    },
    [loadJobDetail]
  );

  const handlePollRefresh = useCallback(() => {
    void loadJobDetail(true);
  }, [loadJobDetail]);

  const { sseConnected } = useJobProgressEvents(
    id,
    detail?.job.status,
    handleSseEvent,
    handlePollRefresh
  );

  const handleSaveScript = async () => {
    if (!id) return;
    setActionError(null);
    setSavingScript(true);
    try {
      const updatedPayload: ParsedScriptPayload = {
        ...parsedScript,
        narration: scriptNarration,
        lyrics: songLyrics,
      };
      const updated = await apiClient<JobDetailResponse>(`/jobs/${id}/script`, {
        method: 'PUT',
        body: JSON.stringify({
          scriptJson: JSON.stringify(updatedPayload),
        }),
      });
      setDetail(updated);
      setScriptSaved(true);
      setTimeout(() => setScriptSaved(false), 2500);
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : t('job_save_script_failed'));
    } finally {
      setSavingScript(false);
    }
  };

  const handleApproveScriptOrPublish = async () => {
    if (!id || !detail) return;
    setActionError(null);
    setApproving(true);
    try {
      const endpoint =
        detail.job.status === 'AWAITING_APPROVAL' ? `/jobs/${id}/approve` : `/jobs/${id}/script/approve`;
      await apiClient(endpoint, { method: 'POST', body: JSON.stringify({ approved: true }) });
      await loadJobDetail(true);
      setActiveTab('scenes');
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : t('job_approve_failed'));
    } finally {
      setApproving(false);
    }
  };

  const handleCancelJob = async () => {
    if (!id) return;
    setActionError(null);
    setMutatingJob(true);
    try {
      await apiClient(`/jobs/${id}/cancel`, { method: 'POST' });
      await loadJobDetail(true);
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : t('job_cancel_failed'));
    } finally {
      setMutatingJob(false);
    }
  };

  const handleRetryJob = async () => {
    if (!id) return;
    setActionError(null);
    setMutatingJob(true);
    try {
      await apiClient(`/jobs/${id}/retry`, { method: 'POST' });
      await loadJobDetail(true);
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : t('job_retry_failed'));
    } finally {
      setMutatingJob(false);
    }
  };

  const handleRegenerateScene = async (scene: ParsedScriptScene) => {
    if (!id) return;
    setActionError(null);
    setRegeneratingSceneIndex(scene.sceneIndex);
    try {
      await apiClient(`/jobs/${id}/scenes/${scene.sceneIndex}/regenerate`, {
        method: 'POST',
        body: JSON.stringify({
          promptEn: scene.visualPromptEn || '',
          regenerateImage: true,
          regenerateVideo: false,
        }),
      });
      await loadJobDetail(true);
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : t('job_regen_scene_failed'));
    } finally {
      setRegeneratingSceneIndex(null);
    }
  };

  const handleDownload = async () => {
    if (!id) return;
    setActionError(null);
    try {
      const res = await apiClient<{ downloadUrl: string }>(`/jobs/${id}/download`);
      if (!res.downloadUrl) {
        throw new Error(t('job_download_no_link'));
      }
      window.open(res.downloadUrl, '_blank', 'noopener,noreferrer');
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : t('job_download_failed'));
    }
  };

  if (loading) {
    return (
      <AppLayout>
        <div className="py-24 flex flex-col items-center justify-center gap-3 text-slate-500">
          <RotateCw className="w-7 h-7 animate-spin text-indigo-600" />
          <p className="text-xs font-bold">{t('job_loading')}</p>
        </div>
      </AppLayout>
    );
  }

  if (error || !detail) {
    return (
      <AppLayout>
        <div className="max-w-xl mx-auto py-12 space-y-4">
          <div
            role="alert"
            className="p-5 rounded-3xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900 text-red-700 dark:text-red-300 text-xs flex items-start gap-3"
          >
            <AlertCircle className="w-5 h-5 flex-shrink-0" />
            <div className="space-y-2">
              <p className="font-bold">{error || t('job_not_found')}</p>
              <div className="flex items-center gap-3">
                <button
                  type="button"
                  onClick={() => void loadJobDetail(false)}
                  className="px-3 py-1.5 rounded-lg bg-red-600 text-white font-bold"
                >
                  {t('job_retry')}
                </button>
                <Link to="/app/videos" className="font-bold underline">
                  {t('job_back_to_videos')}
                </Link>
              </div>
            </div>
          </div>
        </div>
      </AppLayout>
    );
  }

  const { job, assets, distributionTargets } = detail;
  const computedProgress = computeProgressFromJob(job.status, job.currentStage);
  const progressPercent = liveProgressOverride ?? computedProgress;
  const scenes: ParsedScriptScene[] = Array.isArray(parsedScript.scenes) ? parsedScript.scenes : [];
  const renderAssets = assets.filter((a) => a.type === 'RENDER');
  const sceneImageMap = new Map(
    assets.filter((a) => a.type === 'SCENE_IMAGE' && a.sceneIndex != null).map((a) => [a.sceneIndex!, a])
  );
  const isTerminal =
    job.status === 'COMPLETED' ||
    job.status === 'FAILED' ||
    job.status === 'CANCELLED' ||
    job.status === 'MODERATION_BLOCKED';

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        {actionError && (
          <div
            role="alert"
            className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900 text-red-700 dark:text-red-300 text-xs flex items-center justify-between gap-3"
          >
            <div className="flex items-center gap-2">
              <AlertCircle className="w-4 h-4 flex-shrink-0" />
              <span>{actionError}</span>
            </div>
            <button
              type="button"
              onClick={() => setActionError(null)}
              className="font-bold underline"
            >
              {t('job_close')}
            </button>
          </div>
        )}

        {/* Top Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Link
              to="/app/videos"
              aria-label={t('job_back_to_videos')}
              className="p-2 rounded-xl border border-slate-200 dark:border-slate-800 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              <ArrowLeft className="w-4 h-4" />
            </Link>
            <div>
              <div className="flex items-center gap-2">
                <h1 className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white">
                  {job.topic}
                </h1>
                <span className="text-xs font-mono text-slate-400">#{job.id.slice(0, 8)}</span>
              </div>
              <p className="text-xs text-slate-500">
                {(job.requestedFormats || []).join(', ')} • {job.language.toUpperCase()} • {job.publishMode}
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            {job.status === 'FAILED' && (
              <button
                type="button"
                onClick={handleRetryJob}
                disabled={mutatingJob}
                className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-amber-600 text-white text-xs font-bold hover:bg-amber-700 disabled:opacity-50"
              >
                <RefreshCw className="w-3.5 h-3.5" />
                <span>{t('job_retry')}</span>
              </button>
            )}
            {!isTerminal && (
              <button
                type="button"
                onClick={handleCancelJob}
                disabled={mutatingJob}
                className="flex items-center gap-1.5 px-3 py-2 rounded-xl border border-red-200 dark:border-red-900 text-red-600 text-xs font-bold hover:bg-red-50 disabled:opacity-50"
              >
                <XCircle className="w-3.5 h-3.5" />
                <span>{t('job_cancel')}</span>
              </button>
            )}
            <button
              type="button"
              onClick={handleDownload}
              className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 text-xs font-bold hover:bg-slate-200 dark:hover:bg-slate-700"
            >
              <Download className="w-3.5 h-3.5" />
              <span>{t('job_download')}</span>
            </button>
            <button
              type="button"
              onClick={() => void loadJobDetail(true)}
              aria-label={t('job_refresh_aria')}
              className="p-2 rounded-xl text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
              title={t('job_refresh')}
            >
              <RefreshCw className="w-4 h-4" />
            </button>
          </div>
        </div>

        {/* Live Pipeline Progress Indicator */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
          <div className="flex items-center justify-between text-xs font-bold">
            <div className="flex items-center gap-2 text-indigo-600 dark:text-indigo-400">
              {!isTerminal && <RotateCw className="w-4 h-4 animate-spin" />}
              <span>
                {t('job_status_label')}: {JOB_STATUS_KEYS[job.status] ? t(JOB_STATUS_KEYS[job.status]) : job.status}{' '}
                {job.currentStage ? `(${JOB_STAGE_KEYS[job.currentStage] ? t(JOB_STAGE_KEYS[job.currentStage]) : job.currentStage})` : ''}
              </span>
              {!isTerminal && (
                <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-300">
                  <Radio className="w-3 h-3" />
                  {sseConnected ? t('job_live_sse') : t('job_polling')}
                </span>
              )}
            </div>
            <span className="text-slate-900 dark:text-white font-mono">{progressPercent}%</span>
          </div>

          <div className="w-full bg-slate-100 dark:bg-slate-800 h-2.5 rounded-full overflow-hidden">
            <div
              className="bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 h-full transition-all duration-500"
              style={{ width: `${progressPercent}%` }}
            />
          </div>

          {job.errorMessage && (
            <div className="p-3 rounded-xl bg-red-50 dark:bg-red-950/40 text-red-700 dark:text-red-300 text-xs">
              <strong>{t('job_error_label')} ({job.errorCode || 'ERR'}):</strong> {job.errorMessage}
            </div>
          )}

          {/* Stepper sub-badges */}
          <div className="grid grid-cols-2 sm:grid-cols-5 gap-2 text-[11px] font-semibold pt-1 text-slate-400">
            <div className={`flex items-center gap-1 ${progressPercent >= 20 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 1. {t('job_stage_script')}
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 50 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 2. {t('job_stage_music')}
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 68 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 3. {t('job_stage_images')}
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 90 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 4. {t('job_stage_montage')}
            </div>
            <div className={`flex items-center gap-1 ${progressPercent === 100 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 5. {t('job_stage_publish')}
            </div>
          </div>
        </div>

        {/* Navigation Tabs */}
        <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 dark:border-slate-800 pb-2">
          <button
            type="button"
            onClick={() => setActiveTab('script')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'script'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            {t('job_tab_script')}
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('scenes')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'scenes'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            {t('job_tab_scenes')} ({scenes.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('preview')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'preview'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            {t('job_tab_player')} ({renderAssets.length})
          </button>
          <button
            type="button"
            onClick={() => setActiveTab('youtube')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'youtube'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            {t('job_tab_youtube')} ({distributionTargets.length})
          </button>
        </div>

        {/* TAB 1: SCRIPT EDITOR & APPROVAL */}
        {activeTab === 'script' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  {t('job_script_title')}
                </h3>
                <p className="text-xs text-slate-500">
                  {detail.scriptJson
                    ? t('job_script_editable')
                    : t('job_script_generating')}
                </p>
              </div>

              <div className="flex items-center gap-2">
                <button
                  type="button"
                  onClick={handleSaveScript}
                  disabled={savingScript || !detail.scriptJson}
                  className="flex items-center gap-1.5 px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-bold text-slate-700 dark:text-slate-300 hover:bg-slate-50 disabled:opacity-50"
                >
                  {scriptSaved ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Edit3 className="w-3.5 h-3.5" />}
                  <span>{scriptSaved ? t('job_saved') : t('job_save_changes')}</span>
                </button>

                {(job.status === 'SCRIPT_READY' || job.status === 'AWAITING_APPROVAL') && (
                  <button
                    type="button"
                    onClick={handleApproveScriptOrPublish}
                    disabled={approving}
                    className="flex items-center gap-1.5 px-5 py-2 rounded-xl bg-gradient-to-r from-indigo-600 to-pink-600 text-white text-xs font-extrabold shadow-md hover:opacity-95 disabled:opacity-50"
                  >
                    <CheckCircle2 className="w-3.5 h-3.5" />
                    <span>
                      {approving
                        ? t('job_approving')
                        : job.status === 'AWAITING_APPROVAL'
                          ? t('job_approve_publish')
                          : t('job_approve_script')}
                    </span>
                  </button>
                )}
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                  {t('job_narration_label')}
                </label>
                <textarea
                  rows={6}
                  value={scriptNarration}
                  onChange={(e) => setScriptNarration(e.target.value)}
                  className="w-full p-4 rounded-2xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs leading-relaxed focus:outline-none focus:ring-2 focus:ring-indigo-500"
                />
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                  {t('job_lyrics_label')}
                </label>
                <textarea
                  rows={6}
                  value={songLyrics}
                  onChange={(e) => setSongLyrics(e.target.value)}
                  className="w-full p-4 rounded-2xl bg-indigo-50/40 dark:bg-indigo-950/30 border border-indigo-200 dark:border-indigo-800 text-xs leading-relaxed focus:outline-none focus:ring-2 focus:ring-indigo-500 font-serif"
                />
              </div>
            </div>
          </div>
        )}

        {/* TAB 2: SCENES GRID WITH REGENERATION */}
        {activeTab === 'scenes' && (
          <div className="space-y-4">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-slate-900 dark:text-white">
                {t('job_scenes_title')}
              </h3>
              <span className="text-xs text-slate-500">
                {t('job_scenes_hint')}
              </span>
            </div>

            {scenes.length === 0 ? (
              <div className="bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
                {t('job_scenes_empty')}
              </div>
            ) : (
              <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
                {scenes.map((scene) => {
                  const asset = sceneImageMap.get(scene.sceneIndex);
                  const isRegen = regeneratingSceneIndex === scene.sceneIndex;
                  return (
                    <div
                      key={scene.sceneIndex}
                      className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col justify-between"
                    >
                      <div>
                        <div className="h-44 bg-slate-900 relative flex flex-col justify-between text-white overflow-hidden">
                          {asset?.presignedUrl ? (
                            <img
                              src={asset.presignedUrl}
                              alt={scene.title || `${t('job_scene_n')} ${scene.sceneIndex}`}
                              className="absolute inset-0 w-full h-full object-cover"
                            />
                          ) : null}
                          <div className="relative z-10 p-3 flex justify-between items-center text-xs">
                            <span className="px-2 py-0.5 rounded-md bg-black/50 backdrop-blur-sm font-bold">
                              #{scene.sceneIndex} {scene.durationSec ? `• ${scene.durationSec}s` : ''}
                            </span>
                            <span className="px-2 py-0.5 rounded-md bg-emerald-600/90 text-white font-bold text-[10px]">
                              {asset ? t('job_scene_ready') : t('job_scene_pending')}
                            </span>
                          </div>
                          <div className="relative z-10 m-3 text-center font-bold text-xs bg-black/45 backdrop-blur-sm p-1.5 rounded-xl">
                            {scene.title || `${t('job_scene_n')} ${scene.sceneIndex}`}
                          </div>
                        </div>

                        <div className="p-4 space-y-2">
                          <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
                            {scene.visualPromptEn || scene.narration || t('job_no_prompt')}
                          </p>
                        </div>
                      </div>

                      <div className="p-4 border-t border-slate-100 dark:border-slate-800">
                        <button
                          type="button"
                          onClick={() => void handleRegenerateScene(scene)}
                          disabled={isRegen}
                          className="w-full flex items-center justify-center gap-1.5 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-xs font-bold text-slate-700 dark:text-slate-300 transition-colors disabled:opacity-50"
                        >
                          <RotateCw className={`w-3.5 h-3.5 ${isRegen ? 'animate-spin text-indigo-600' : ''}`} />
                          <span>{isRegen ? t('job_regen_busy') : t('job_regen')}</span>
                        </button>
                      </div>
                    </div>
                  );
                })}
              </div>
            )}
          </div>
        )}

        {/* TAB 3: VIDEO PLAYERS */}
        {activeTab === 'preview' && (
          <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
            {renderAssets.length === 0 ? (
              <div className="md:col-span-2 bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
                {t('job_player_empty')}
              </div>
            ) : (
              renderAssets.map((asset) => (
                <div
                  key={asset.id}
                  className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4"
                >
                  <div className="flex items-center justify-between">
                    <div className="flex items-center gap-2 font-bold text-sm text-slate-900 dark:text-white">
                      {asset.format === 'SHORTS_9_16' ? (
                        <Film className="w-4 h-4 text-pink-500" />
                      ) : (
                        <Tv className="w-4 h-4 text-indigo-500" />
                      )}
                      <span>{asset.format || 'VIDEO'} ({asset.language?.toUpperCase() || 'UZ'})</span>
                    </div>
                    {asset.sizeBytes ? (
                      <span className="text-xs text-slate-400">
                        {(asset.sizeBytes / (1024 * 1024)).toFixed(1)} {t('job_unit_mb')}
                      </span>
                    ) : null}
                  </div>
                  {asset.presignedUrl ? (
                    <video
                      controls
                      preload="metadata"
                      src={asset.presignedUrl}
                      className="w-full rounded-2xl bg-slate-950 max-h-96"
                    />
                  ) : (
                    <div className="p-6 text-center text-xs text-slate-400">{t('job_video_no_link')}</div>
                  )}
                </div>
              ))
            )}
          </div>
        )}

        {/* TAB 4: YOUTUBE DISTRIBUTION */}
        {activeTab === 'youtube' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
            <div>
              <h3 className="text-base font-bold text-slate-900 dark:text-white">
                {t('job_yt_title')}
              </h3>
              <p className="text-xs text-slate-500">
                {t('job_yt_desc')}
              </p>
            </div>

            {distributionTargets.length === 0 ? (
              <div className="text-center py-8 text-xs text-slate-400">
                {t('job_yt_empty')}
              </div>
            ) : (
              <div className="space-y-4">
                {distributionTargets.map((target) => (
                  <div
                    key={target.id}
                    className="p-4 rounded-2xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 space-y-2 text-xs"
                  >
                    <div className="flex justify-between">
                      <span className="font-semibold text-slate-500">{t('job_yt_channel_format')}:</span>
                      <span className="font-bold text-slate-900 dark:text-white">
                        {target.channelTitle} • {target.format} ({target.language.toUpperCase()})
                      </span>
                    </div>
                    <div className="flex justify-between">
                      <span className="font-semibold text-slate-500">{t('job_yt_status')}:</span>
                      <span className="font-bold text-indigo-600 dark:text-indigo-400">{DIST_STATUS_KEYS[target.status] ? t(DIST_STATUS_KEYS[target.status]) : target.status}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="font-semibold text-slate-500">{t('job_yt_video_id')}:</span>
                      <span className="font-mono text-slate-900 dark:text-white">
                        {target.youtubeVideoId || '—'}
                      </span>
                    </div>
                    {target.lastError && (
                      <div className="text-red-600 dark:text-red-400 pt-1">
                        {t('job_yt_error')}: {target.lastError}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            )}
          </div>
        )}
      </div>
    </AppLayout>
  );
};
