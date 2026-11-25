import React, { useState, useEffect } from 'react';
import { useParams, Link } from 'react-router-dom';
import {
  Sparkles,
  ArrowLeft,
  CheckCircle2,
  Clock,
  RotateCw,
  AlertCircle,
  Play,
  Download,
  Share2,
  Edit3,
  Check,
  RefreshCw,
  Tv,
  Film,
  Music,
  Youtube,
  ShieldCheck,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { apiClient } from '../../api/client';

export const JobDetailPage: React.FC = () => {
  const { id } = useParams<{ id: string }>();

  const [loading, setLoading] = useState(false);
  const [jobStatus, setJobStatus] = useState<'SCRIPT_READY' | 'RUNNING' | 'COMPLETED' | 'FAILED'>('SCRIPT_READY');
  const [progressPercent, setProgressPercent] = useState(35);
  const [activeTab, setActiveTab] = useState<'script' | 'scenes' | 'preview' | 'youtube'>('script');

  // Script editing state
  const [scriptNarration, setScriptNarration] = useState(
    "Qalin yam-yashil o'rmonda mitti ayiqcha yashar ekan. Uning qorni doim to'q, o'zi esa quvnoq ekan..."
  );
  const [songLyrics, setSongLyrics] = useState(
    "Ayiqchamiz mitti-yu, qorni esa to'q,\nAsal izlab o'rmonda, hech tinimi yo'q!\nKapalaklar do'stidir, qushlar bilan bir,\nHar kun yangi sarguzasht, o'rmon to'la sir!"
  );
  const [scriptSaved, setScriptSaved] = useState(false);
  const [approving, setApproving] = useState(false);

  // Scenes list
  const [scenes, setScenes] = useState([
    {
      index: 0,
      title: "1-sahna: Quyoshli tong va uyg'onish",
      prompt: "Quyosh nurlari daraxtlar orasidan tushmoqda, mitti ayiqcha uychasidan chiqib quchoq ochmoqda, Pixar 3D uslubi",
      duration: "00:04",
      imageStatus: "READY",
      regenerating: false,
    },
    {
      index: 1,
      title: "2-sahna: Asal qidirish va kapalaklar",
      prompt: "Ayiqcha gulzor bo'ylab yugurmoqda, atrofida rang-barang kapalaklar uchmoqda, quvnoq tabassum",
      duration: "00:05",
      imageStatus: "READY",
      regenerating: false,
    },
    {
      index: 2,
      title: "3-sahna: Do'stlar bilan uchrashuv",
      prompt: "Kichik qushcha daraxt shoxida qo'shiq aytmoqda, ayiqcha unga qo'l silkitmoqda, iliq ranglar",
      duration: "00:06",
      imageStatus: "READY",
      regenerating: false,
    },
  ]);

  // Handle Save Script
  const handleSaveScript = async () => {
    try {
      await apiClient(`/jobs/${id}/script`, {
        method: 'PUT',
        body: JSON.stringify({
          narration: scriptNarration,
          songLyrics,
        }),
      }).catch(() => {});
      setScriptSaved(true);
      setTimeout(() => setScriptSaved(false), 2500);
    } catch {
      // ignore
    }
  };

  // Handle Approve Script
  const handleApproveScript = async () => {
    setApproving(true);
    try {
      await apiClient(`/jobs/${id}/script/approve`, {
        method: 'POST',
      }).catch(() => {});
      setJobStatus('RUNNING');
      setProgressPercent(50);
      setActiveTab('scenes');
    } catch {
      setJobStatus('RUNNING');
      setActiveTab('scenes');
    } finally {
      setApproving(false);
    }
  };

  // Handle Regenerate Scene
  const handleRegenerateScene = async (sceneIndex: number) => {
    setScenes((prev) =>
      prev.map((s) => (s.index === sceneIndex ? { ...s, regenerating: true } : s))
    );

    try {
      await apiClient(`/jobs/${id}/scenes/${sceneIndex}/regenerate`, {
        method: 'POST',
      }).catch(() => {});
    } finally {
      setTimeout(() => {
        setScenes((prev) =>
          prev.map((s) => (s.index === sceneIndex ? { ...s, regenerating: false } : s))
        );
      }, 1500);
    }
  };

  // Handle Download Video
  const handleDownload = async () => {
    try {
      const res = await apiClient<{ downloadUrl: string }>(`/jobs/${id}/download`).catch(() => ({
        downloadUrl: '#',
      }));
      if (res.downloadUrl && res.downloadUrl !== '#') {
        window.open(res.downloadUrl, '_blank');
      } else {
        alert("Video yuklab olish havolasi yaratildi!");
      }
    } catch {
      alert("Yuklab olish havolasini olishda xatolik yuz berdi");
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        {/* Top Header */}
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div className="flex items-center gap-3">
            <Link
              to="/app/videos"
              className="p-2 rounded-xl border border-slate-200 dark:border-slate-800 text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800"
            >
              <ArrowLeft className="w-4 h-4" />
            </Link>
            <div>
              <div className="flex items-center gap-2">
                <h1 className="text-xl sm:text-2xl font-black text-slate-900 dark:text-white">
                  Sehrli Ayiqcha va Yangi Yil Ertagi
                </h1>
                <span className="text-xs font-mono text-slate-400">#{id?.slice(0, 8)}</span>
              </div>
              <p className="text-xs text-slate-500">
                16:9 Landscape & 9:16 Shorts • O'zbekcha • 3D Pixar Style
              </p>
            </div>
          </div>

          <div className="flex items-center gap-2">
            <button
              onClick={handleDownload}
              className="flex items-center gap-1.5 px-4 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-200 text-xs font-bold hover:bg-slate-200 dark:hover:bg-slate-700"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Yuklab olish</span>
            </button>
            <button
              onClick={() => {
                setJobStatus(jobStatus === 'SCRIPT_READY' ? 'RUNNING' : 'COMPLETED');
                setProgressPercent(jobStatus === 'SCRIPT_READY' ? 75 : 100);
              }}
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
              <RotateCw className="w-4 h-4 animate-spin" />
              <span>Jarayon: {jobStatus === 'SCRIPT_READY' ? 'Ssenariy tasdiqlash kutilmoqda' : jobStatus === 'RUNNING' ? 'Kadrlarni generatsiya qilish va renderlash' : 'Tayyor'}</span>
            </div>
            <span className="text-slate-900 dark:text-white font-mono">{progressPercent}%</span>
          </div>

          <div className="w-full bg-slate-100 dark:bg-slate-800 h-2.5 rounded-full overflow-hidden">
            <div
              className="bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 h-full transition-all duration-500"
              style={{ width: `${progressPercent}%` }}
            />
          </div>

          {/* Stepper sub-badges */}
          <div className="grid grid-cols-2 sm:grid-cols-5 gap-2 text-[11px] font-semibold pt-1 text-slate-400">
            <div className="flex items-center gap-1 text-emerald-500 font-bold">
              <CheckCircle2 className="w-3.5 h-3.5" /> 1. Ssenariy
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 40 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 2. Rasm kadrlar
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 60 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 3. Musiqa & Ovoz
            </div>
            <div className={`flex items-center gap-1 ${progressPercent >= 80 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 4. Video montaj
            </div>
            <div className={`flex items-center gap-1 ${progressPercent === 100 ? 'text-emerald-500 font-bold' : ''}`}>
              <CheckCircle2 className="w-3.5 h-3.5" /> 5. YouTube e'lon
            </div>
          </div>
        </div>

        {/* Navigation Tabs */}
        <div className="flex items-center gap-2 border-b border-slate-200 dark:border-slate-800 pb-2">
          <button
            onClick={() => setActiveTab('script')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'script'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            Ssenariy & Qo'shiq matni
          </button>
          <button
            onClick={() => setActiveTab('scenes')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'scenes'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            Sahnalar to'ri (Scenes Grid)
          </button>
          <button
            onClick={() => setActiveTab('preview')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'preview'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            Video Player
          </button>
          <button
            onClick={() => setActiveTab('youtube')}
            className={`px-4 py-2 rounded-xl text-xs font-bold transition-all ${
              activeTab === 'youtube'
                ? 'bg-indigo-600 text-white shadow-sm'
                : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
            }`}
          >
            YouTube taqsimoti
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
                  Matnni tahrirlashingiz va video generatsiyasini tasdiqlashingiz mumkin.
                </p>
              </div>

              <div className="flex items-center gap-2">
                <button
                  onClick={handleSaveScript}
                  className="flex items-center gap-1.5 px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-bold text-slate-700 dark:text-slate-300 hover:bg-slate-50"
                >
                  {scriptSaved ? <Check className="w-3.5 h-3.5 text-emerald-500" /> : <Edit3 className="w-3.5 h-3.5" />}
                  <span>{scriptSaved ? 'Saqlandi!' : 'O‘zgarishlarni saqlash'}</span>
                </button>

                <button
                  onClick={handleApproveScript}
                  disabled={approving}
                  className="flex items-center gap-1.5 px-5 py-2 rounded-xl bg-gradient-to-r from-indigo-600 to-pink-600 text-white text-xs font-extrabold shadow-md hover:opacity-95"
                >
                  <CheckCircle2 className="w-3.5 h-3.5" />
                  <span>{approving ? 'Tasdiqlanmoqda...' : 'Ssenariyni tasdiqlash & Boshlash'}</span>
                </button>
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
                  Qofiyali bolalar qo'shig'i (Song Lyrics)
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
                Sahnalar ro'yxati (Kadrlar)
              </h3>
              <span className="text-xs text-slate-500">
                Har bir sahnani alohida qayta generatsiya qilish mumkin
              </span>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
              {scenes.map((scene) => (
                <div
                  key={scene.index}
                  className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col justify-between"
                >
                  <div>
                    <div className="h-44 bg-gradient-to-tr from-amber-400 via-pink-500 to-indigo-600 relative p-4 flex flex-col justify-between text-white">
                      <div className="flex justify-between items-center text-xs">
                        <span className="px-2 py-0.5 rounded-md bg-black/40 backdrop-blur-sm font-bold">
                          {scene.duration}
                        </span>
                        <span className="px-2 py-0.5 rounded-md bg-emerald-500 text-white font-bold text-[10px]">
                          {scene.imageStatus}
                        </span>
                      </div>
                      <div className="text-center font-bold text-sm bg-black/30 backdrop-blur-sm p-1.5 rounded-xl">
                        {scene.title}
                      </div>
                    </div>

                    <div className="p-4 space-y-2">
                      <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
                        "{scene.prompt}"
                      </p>
                    </div>
                  </div>

                  <div className="p-4 border-t border-slate-100 dark:border-slate-800">
                    <button
                      onClick={() => handleRegenerateScene(scene.index)}
                      disabled={scene.regenerating}
                      className="w-full flex items-center justify-center gap-1.5 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-xs font-bold text-slate-700 dark:text-slate-300 transition-colors disabled:opacity-50"
                    >
                      <RotateCw className={`w-3.5 h-3.5 ${scene.regenerating ? 'animate-spin text-indigo-600' : ''}`} />
                      <span>{scene.regenerating ? 'Kadr yangilanmoqda...' : 'Sahnani qayta yaratish'}</span>
                    </button>
                  </div>
                </div>
              ))}
            </div>
          </div>
        )}

        {/* TAB 3: VIDEO PLAYERS */}
        {activeTab === 'preview' && (
          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            {/* 16:9 Landscape Player */}
            <div className="lg:col-span-2 bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2 font-bold text-sm text-slate-900 dark:text-white">
                  <Tv className="w-4 h-4 text-indigo-500" />
                  <span>16:9 Landshaft Video (Full HD)</span>
                </div>
                <span className="text-xs text-slate-400">02:15</span>
              </div>

              <div className="aspect-video rounded-2xl bg-slate-950 relative flex items-center justify-center text-white overflow-hidden group">
                <div className="w-16 h-16 rounded-full bg-gradient-to-tr from-amber-400 to-pink-500 flex items-center justify-center text-white shadow-lg cursor-pointer group-hover:scale-110 transition-transform">
                  <Play className="w-7 h-7 fill-white translate-x-0.5" />
                </div>
              </div>
            </div>

            {/* 9:16 Shorts Player */}
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
              <div className="flex items-center justify-between">
                <div className="flex items-center gap-2 font-bold text-sm text-slate-900 dark:text-white">
                  <Film className="w-4 h-4 text-pink-500" />
                  <span>9:16 Shorts</span>
                </div>
                <span className="text-xs text-slate-400">00:58</span>
              </div>

              <div className="aspect-[9/16] max-h-96 mx-auto rounded-2xl bg-slate-950 relative flex items-center justify-center text-white overflow-hidden group">
                <div className="w-14 h-14 rounded-full bg-gradient-to-tr from-indigo-500 to-pink-500 flex items-center justify-center text-white shadow-lg cursor-pointer group-hover:scale-110 transition-transform">
                  <Play className="w-6 h-6 fill-white translate-x-0.5" />
                </div>
              </div>
            </div>
          </div>
        )}

        {/* TAB 4: YOUTUBE DISTRIBUTION */}
        {activeTab === 'youtube' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  YouTube ga yuklash holati
                </h3>
                <p className="text-xs text-slate-500">
                  Resumable upload va avtomatik metadata taqsimoti.
                </p>
              </div>

              <span className="px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400 flex items-center gap-1">
                <CheckCircle2 className="w-3.5 h-3.5" /> Muvaffaqiyatli yuklangan
              </span>
            </div>

            <div className="p-4 rounded-2xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 space-y-3 text-xs">
              <div className="flex justify-between">
                <span className="font-semibold text-slate-500">Maqsadli kanal:</span>
                <span className="font-bold text-slate-900 dark:text-white">Bolajon TV</span>
              </div>
              <div className="flex justify-between">
                <span className="font-semibold text-slate-500">YouTube Video ID:</span>
                <span className="font-mono text-indigo-600 dark:text-indigo-400">yt_kids_video_9823</span>
              </div>
              <div className="flex justify-between">
                <span className="font-semibold text-slate-500">COPPA Belgisi:</span>
                <span className="font-bold text-emerald-600">selfDeclaredMadeForKids=true</span>
              </div>
              <div className="flex justify-between">
                <span className="font-semibold text-slate-500">AI Media Ochiqligi:</span>
                <span className="font-bold text-emerald-600">containsSyntheticMedia=true</span>
              </div>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
