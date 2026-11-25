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
      setError(err instanceof Error ? err.message : "Vazifa ma'lumotlarini yuklab bo'lmadi");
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
      setActionError(err instanceof Error ? err.message : "Ssenariyni saqlashda xatolik yuz berdi");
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
      setActionError(err instanceof Error ? err.message : 'Tasdiqlashda xatolik yuz berdi');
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
      setActionError(err instanceof Error ? err.message : 'Vazifani bekor qilishda xatolik');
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
      setActionError(err instanceof Error ? err.message : 'Vazifani qayta urinishda xatolik');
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
      setActionError(err instanceof Error ? err.message : 'Sahnani qayta generatsiya qilishda xatolik');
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
        throw new Error('Yuklab olish havolasi qaytarilmadi');
      }
      window.open(res.downloadUrl, '_blank', 'noopener,noreferrer');
    } catch (err: unknown) {
      setActionError(err instanceof Error ? err.message : 'Yuklab olish havolasini olishda xatolik yuz berdi');
    }
  };

  if (loading) {
    return (
      <AppLayout>
        <div className="py-24 flex flex-col items-center justify-center gap-3 text-slate-500">
          <RotateCw className="w-7 h-7 animate-spin text-indigo-600" />
          <p className="text-xs font-bold">Vazifa tafsilotlari yuklanmoqda...</p>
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
              <p className="font-bold">{error || 'Vazifa topilmadi'}</p>
              <div className="flex items-center gap-3">
                <button
                  type="button"
                  onClick={() => void loadJobDetail(false)}
                  className="px-3 py-1.5 rounded-lg bg-red-600 text-white font-bold"
                >
                  Qayta urinish
                </button>
                <Link to="/app/videos" className="font-bold underline">
                  Videolar ro‘yxatiga qaytish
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
              Yopish
            </button>
          </div>
        )}

        {/* Top Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Link
              to="/app/videos"
              aria-label="Videolar ro'yxatiga qaytish"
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
                <span>Qayta urinish</span>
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
                <span>Bekor qilish</span>
              </button>
            )}
            <button
              type="button"
              onClick={handleDownload}
              className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 text-xs font-bold hover:bg-slate-200 dark:hover:bg-slate-700"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Yuklab olish</span>
            </button>
            <button
              type="button"
              onClick={() => void loadJobDetail(true)}
              aria-label="Vazifa holatini yangilash"
              className="p-2 rounded-xl text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
              title="Yangilash"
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
                Holat: {job.status} {job.currentStage ? `(${job.currentStage})` : ''}
              </span>
              {!isTerminal && (
                <span className="inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[10px] bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-300">
                  <Radio className="w-3 h-3" />
                  {sseConnected ? 'Jonli SSE' : 'Polling'}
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
              <strong>Xato ({job.errorCode || 'ERR'}):</strong> {job.errorMessage}
            </div>
          )}

          {/* Stepper sub-badges */}
          <div className="grid grid-cols-2 sm:grid-cols-5 gap-2 text-[11px] font-semibold pt-1 text-slate-400">
            <div className={`flex items-center gap-1 ${progressPercent >= 20 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 1. Ssenariy
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 50 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 2. Musiqa &amp; Qahramon
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 68 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 3. Rasm &amp; Kadrlar
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 90 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 4. Video montaj
            </div>
            <div className={`flex items-center gap-1 ${progressPercent === 100 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 5. YouTube e‘lon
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
            Ssenariy &amp; Qo‘shiq matni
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
            Sahnalar to‘ri ({scenes.length})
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
            Video Player ({renderAssets.length})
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
            YouTube taqsimoti ({distributionTargets.length})
          </button>
        </div>

        {/* TAB 1: SCRIPT EDITOR & APPROVAL */}
        {activeTab === 'script' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
            <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  AI tomonidan tuzilgan ssenariy
                </h3>
                <p className="text-xs text-slate-500">
                  {detail.scriptJson
                    ? 'Matnni tahrirlashingiz va tasdiqlashingiz mumkin.'
                    : 'Ssenariy hali generatsiya qilinmoqda...'}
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
                  <span>{scriptSaved ? 'Saqlandi!' : "O‘zgarishlarni saqlash"}</span>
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
                        ? 'Tasdiqlanmoqda...'
                        : job.status === 'AWAITING_APPROVAL'
                          ? 'YouTube ga nashrni tasdiqlash'
                          : 'Ssenariyni tasdiqlash'}
                    </span>
                  </button>
                )}
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                  Kirish nutqi / Hikoya matni (Narration)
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
                  Qofiyali bolalar qo‘shig‘i (Song Lyrics)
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
                Sahnalar ro‘yxati (Kadrlar)
              </h3>
              <span className="text-xs text-slate-500">
                Har bir sahnani alohida qayta generatsiya qilish mumkin
              </span>
            </div>

            {scenes.length === 0 ? (
              <div className="bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
                Hozircha sahnalar yaratilmagan. Ssenariy bosqichi yakunlangach bu yerda ko‘rinadi.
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
                              alt={scene.title || `Sahna ${scene.sceneIndex}`}
                              className="absolute inset-0 w-full h-full object-cover"
                            />
                          ) : null}
                          <div className="relative z-10 p-3 flex justify-between items-center text-xs">
                            <span className="px-2 py-0.5 rounded-md bg-black/50 backdrop-blur-sm font-bold">
                              #{scene.sceneIndex} {scene.durationSec ? `• ${scene.durationSec}s` : ''}
                            </span>
                            <span className="px-2 py-0.5 rounded-md bg-emerald-600/90 text-white font-bold text-[10px]">
                              {asset ? 'READY' : 'PENDING'}
                            </span>
                          </div>
                          <div className="relative z-10 m-3 text-center font-bold text-xs bg-black/45 backdrop-blur-sm p-1.5 rounded-xl">
                            {scene.title || `Sahna ${scene.sceneIndex}`}
                          </div>
                        </div>

                        <div className="p-4 space-y-2">
                          <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
                            {scene.visualPromptEn || scene.narration || 'Prompt mavjud emas'}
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
                          <span>{isRegen ? 'Kadr yangilanmoqda...' : 'Sahnani qayta yaratish'}</span>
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
                Tayyor render qilingan video hali mavjud emas. Render bosqichi yakunlangach player faollashadi.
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
                        {(asset.sizeBytes / (1024 * 1024)).toFixed(1)} MB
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
                    <div className="p-6 text-center text-xs text-slate-400">Video havolasi yaratilmadi</div>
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
                YouTube ga yuklash holati
              </h3>
              <p className="text-xs text-slate-500">
                Resumable upload va avtomatik metadata taqsimoti.
              </p>
            </div>

            {distributionTargets.length === 0 ? (
              <div className="text-center py-8 text-xs text-slate-400">
                Ushbu vazifa uchun YouTube taqsimot kanallari biriktirilmagan.
              </div>
            ) : (
              <div className="space-y-4">
                {distributionTargets.map((target) => (
                  <div
                    key={target.id}
                    className="p-4 rounded-2xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 space-y-2 text-xs"
                  >
                    <div className="flex justify-between">
                      <span className="font-semibold text-slate-500">Kanal / Format:</span>
                      <span className="font-bold text-slate-900 dark:text-white">
                        {target.channelTitle} • {target.format} ({target.language.toUpperCase()})
                      </span>
                    </div>
                    <div className="flex justify-between">
                      <span className="font-semibold text-slate-500">Holat:</span>
                      <span className="font-bold text-indigo-600 dark:text-indigo-400">{target.status}</span>
                    </div>
                    <div className="flex justify-between">
                      <span className="font-semibold text-slate-500">YouTube Video ID:</span>
                      <span className="font-mono text-slate-900 dark:text-white">
                        {target.youtubeVideoId || '—'}
                      </span>
                    </div>
                    {target.lastError && (
                      <div className="text-red-600 dark:text-red-400 pt-1">
                        Xato: {target.lastError}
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
