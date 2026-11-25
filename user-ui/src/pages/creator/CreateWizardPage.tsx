import React, { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Sparkles,
  ArrowRight,
  ArrowLeft,
  Tv,
  Film,
  Youtube,
  AlertCircle,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { apiClient } from '../../api/client';
import {
  CharacterResponse,
  PublishMode,
  VideoFormat,
  VideoJobResponse,
  YouTubeChannelResponse,
} from '../../types/api';

type UiFormat = '16:9' | '9:16' | '1:1';
type UiPublishMode = 'instant' | 'approval' | 'scheduled';

const FORMAT_ENUM_MAP: Record<UiFormat, VideoFormat> = {
  '16:9': 'LANDSCAPE_16_9',
  '9:16': 'SHORTS_9_16',
  '1:1': 'SQUARE_1_1',
};

const PUBLISH_MODE_MAP: Record<UiPublishMode, PublishMode> = {
  instant: 'AUTO_PUBLISH',
  approval: 'REQUIRE_APPROVAL',
  scheduled: 'SCHEDULE',
};

export const CreateWizardPage: React.FC = () => {
  const navigate = useNavigate();
  const [currentStep, setCurrentStep] = useState(1);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [characters, setCharacters] = useState<CharacterResponse[]>([]);
  const [channels, setChannels] = useState<YouTubeChannelResponse[]>([]);
  const [quotedCredits, setQuotedCredits] = useState<number>(30);

  const [formData, setFormData] = useState({
    prompt: '',
    topic: 'friendship',
    targetAge: '3-5',
    characterIds: [] as string[],
    customCharacterPrompt: '',
    style: 'pixar_3d',
    durationMinutes: 1,
    language: 'uz',
    musicGenre: 'joyful_song',
    formats: ['16:9', '9:16'] as UiFormat[],
    targetChannelIds: [] as string[],
    publishMode: 'approval' as UiPublishMode,
    scheduleTime: '',
    reviewScriptFirst: true,
  });

  useEffect(() => {
    let active = true;
    const loadCatalogs = async () => {
      try {
        const [charsResult, chansResult] = await Promise.allSettled([
          apiClient<CharacterResponse[]>('/characters'),
          apiClient<YouTubeChannelResponse[]>('/youtube/channels'),
        ]);
        if (!active) return;
        const charsRes = charsResult.status === 'fulfilled' ? charsResult.value : [];
        const chansRes = chansResult.status === 'fulfilled' ? chansResult.value : [];
        setCharacters(Array.isArray(charsRes) ? charsRes : []);
        const activeChannels = Array.isArray(chansRes) ? chansRes.filter((c) => c.active) : [];
        setChannels(activeChannels);
        if (activeChannels.length > 0) {
          setFormData((prev) =>
            prev.targetChannelIds.length === 0 ? { ...prev, targetChannelIds: [activeChannels[0].id] } : prev
          );
        }
      } catch {
        // Non-fatal catalog fetch
      }
    };
    void loadCatalogs();
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    let cancelled = false;
    const fetchQuote = async () => {
      try {
        const res = await apiClient<{ totalCredits: number }>('/billing/quote', {
          method: 'POST',
          body: JSON.stringify({
            durationSec: formData.durationMinutes * 60,
            formats: formData.formats.map((f) => FORMAT_ENUM_MAP[f]),
            languages: [formData.language],
            qualityMode: 'STANDARD',
          }),
        });
        if (!cancelled && typeof res.totalCredits === 'number') {
          setQuotedCredits(res.totalCredits);
        }
      } catch {
        // Retain previous estimate if quote endpoint unavailable
      }
    };
    void fetchQuote();
    return () => {
      cancelled = true;
    };
  }, [formData.durationMinutes, formData.formats, formData.language]);

  const steps = [
    { num: 1, title: "G'oya & Mavzu" },
    { num: 2, title: 'Qahramon' },
    { num: 3, title: 'Uslub & Ovoz' },
    { num: 4, title: 'Formatlar & YouTube' },
    { num: 5, title: 'Tasdiqlash & Boshlash' },
  ];

  const handleNext = () => {
    if (currentStep === 1 && !formData.prompt.trim()) {
      setError("Iltimos, multfilm g'oyasi yoki tavsifini kiriting");
      return;
    }
    setError(null);
    if (currentStep < 5) {
      setCurrentStep(currentStep + 1);
    }
  };

  const handleBack = () => {
    setError(null);
    if (currentStep > 1) {
      setCurrentStep(currentStep - 1);
    }
  };

  const toggleFormat = (fmt: UiFormat, checked: boolean) => {
    const next = checked
      ? Array.from(new Set([...formData.formats, fmt]))
      : formData.formats.filter((f) => f !== fmt);
    if (next.length > 0) {
      setFormData({ ...formData, formats: next });
    }
  };

  const toggleCharacter = (id: string) => {
    const exists = formData.characterIds.includes(id);
    setFormData({
      ...formData,
      characterIds: exists ? formData.characterIds.filter((c) => c !== id) : [...formData.characterIds, id],
    });
  };

  const toggleChannel = (id: string) => {
    const exists = formData.targetChannelIds.includes(id);
    setFormData({
      ...formData,
      targetChannelIds: exists
        ? formData.targetChannelIds.filter((c) => c !== id)
        : [...formData.targetChannelIds, id],
    });
  };

  const handleSubmit = async () => {
    if (!formData.prompt.trim()) {
      setError("Iltimos, multfilm g'oyasi yoki tavsifini kiriting");
      return;
    }
    setError(null);
    setLoading(true);

    try {
      const payload = {
        topic: formData.prompt.trim(),
        language: formData.language,
        formats: formData.formats.map((f) => FORMAT_ENUM_MAP[f]),
        publishMode: PUBLISH_MODE_MAP[formData.publishMode],
        targetChannelIds: formData.targetChannelIds,
        characterIds: formData.characterIds,
        requiresScriptReview: formData.reviewScriptFirst,
      };

      const res = await apiClient<VideoJobResponse>('/jobs', {
        method: 'POST',
        body: JSON.stringify(payload),
      });

      if (!res?.id) {
        throw new Error('Server yaratilgan vazifa identifikatorini qaytarmadi');
      }

      navigate(`/app/jobs/${res.id}`);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Vazifani yaratishda xatolik yuz berdi');
    } finally {
      setLoading(false);
    }
  };

  return (
    <AppLayout>
      <div className="max-w-4xl mx-auto space-y-8">
        {/* Header & Stepper */}
        <div>
          <div className="flex items-center justify-between mb-4">
            <div>
              <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
                Yangi multfilm ustasi
              </h1>
              <p className="text-xs text-slate-500">
                AI yordamida g‘oyadan tayyor musiqiy videoga 5 oddiy qadam
              </p>
            </div>
            <div className="text-right">
              <span className="text-xs font-bold text-slate-400">Taxminiy sarf:</span>
              <div className="text-lg font-black text-indigo-600 dark:text-indigo-400">
                {quotedCredits} kredit
              </div>
            </div>
          </div>

          <div className="grid grid-cols-5 gap-2">
            {steps.map((s) => (
              <div
                key={s.num}
                className={`py-2 px-1 text-center rounded-xl border text-xs font-bold transition-all ${
                  currentStep === s.num
                    ? 'bg-indigo-600 text-white border-indigo-600 shadow-md'
                    : currentStep > s.num
                      ? 'bg-emerald-50 dark:bg-emerald-950/40 text-emerald-600 border-emerald-300 dark:border-emerald-800'
                      : 'bg-white dark:bg-slate-900 text-slate-400 border-slate-200 dark:border-slate-800'
                }`}
              >
                <span className="hidden sm:inline">{s.title}</span>
                <span className="sm:hidden">{s.num}</span>
              </div>
            ))}
          </div>
        </div>

        {error && (
          <div
            role="alert"
            className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-800 text-red-700 dark:text-red-300 text-xs flex items-center gap-2"
          >
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {/* Wizard Form Cards */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-10 border border-slate-200 dark:border-slate-800 shadow-sm">
          {currentStep === 1 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  1. Multfilm g‘oyasi va syujeti
                </h3>
                <p className="text-xs text-slate-500">
                  Multfilm nima haqida bo‘lishini tasvirlab bering (AI xavfsiz ssenariy tuzadi).
                </p>
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                  G‘oya tavsifi (Prompt) *
                </label>
                <textarea
                  rows={4}
                  required
                  value={formData.prompt}
                  onChange={(e) => setFormData({ ...formData, prompt: e.target.value })}
                  placeholder="Masalan: Kichik quvnoq ayiqcha o'rmonda kapalaklar bilan do'stlashadi..."
                  className="w-full p-4 rounded-2xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500 leading-relaxed"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Asosiy tarbiyaviy yo‘nalish
                  </label>
                  <select
                    value={formData.topic}
                    onChange={(e) => setFormData({ ...formData, topic: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="friendship">Do‘stlik va o‘rtoqlashish</option>
                    <option value="kindness">Mehr-oqibat</option>
                    <option value="alphabet">Alifbo va harflar</option>
                    <option value="numbers">1 dan 10 gacha sanash</option>
                    <option value="animals">Hayvonlar va tabiat</option>
                    <option value="hygiene">Tozalik qoidalari</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Yosh toifasi
                  </label>
                  <select
                    value={formData.targetAge}
                    onChange={(e) => setFormData({ ...formData, targetAge: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="1-3">Kichkintoylar (1-3 yosh)</option>
                    <option value="3-5">Bog‘cha yoshi (3-5 yosh)</option>
                    <option value="6-9">Maktab yoshi (6-9 yosh)</option>
                  </select>
                </div>
              </div>
            </div>
          )}

          {currentStep === 2 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  2. Doimiy qahramonlar (ixtiyoriy)
                </h3>
                <p className="text-xs text-slate-500">
                  Kutubxonangizdagi saqlangan qahramonlarni tanlang yoki bo‘sh qoldirib yangisini yarating.
                </p>
              </div>

              {characters.length === 0 ? (
                <div className="p-5 rounded-2xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs text-slate-500">
                  Hozircha saqlangan qahramonlar yo‘q. Keyingi bosqichda AI ssenariy asosida yangi qahramon yaratadi.
                </div>
              ) : (
                <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                  {characters.map((ch) => {
                    const selected = formData.characterIds.includes(ch.id);
                    return (
                      <button
                        key={ch.id}
                        type="button"
                        onClick={() => toggleCharacter(ch.id)}
                        className={`p-4 rounded-2xl border text-left transition-all ${
                          selected
                            ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                            : 'border-slate-200 dark:border-slate-800 hover:bg-slate-50 dark:hover:bg-slate-800'
                        }`}
                      >
                        <div className="font-bold text-sm text-slate-900 dark:text-white">{ch.name}</div>
                        <p className="text-[11px] text-slate-500 mt-1 line-clamp-2">{ch.visualDescriptionEn}</p>
                      </button>
                    );
                  })}
                </div>
              )}
            </div>
          )}

          {currentStep === 3 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  3. Vizual uslub, davomiylik va til
                </h3>
              </div>

              <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                {[
                  { id: 'pixar_3d', label: '3D Pixar uslubi' },
                  { id: 'classic_2d', label: 'Klassik 2D' },
                  { id: 'claymation', label: 'Plastilin ertak' },
                  { id: 'pastel_watercolor', label: 'Yumshoq Akvarel' },
                ].map((s) => (
                  <button
                    key={s.id}
                    type="button"
                    onClick={() => setFormData({ ...formData, style: s.id })}
                    className={`p-3 rounded-xl border text-center text-xs transition-all ${
                      formData.style === s.id
                        ? 'border-indigo-600 bg-indigo-50/60 dark:bg-indigo-950/40 text-indigo-600 dark:text-indigo-400 font-bold shadow-sm'
                        : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400'
                    }`}
                  >
                    {s.label}
                  </button>
                ))}
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Davomiyligi
                  </label>
                  <select
                    value={formData.durationMinutes}
                    onChange={(e) => setFormData({ ...formData, durationMinutes: Number(e.target.value) })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm"
                  >
                    <option value={1}>1 daqiqa (60 sek)</option>
                    <option value={2}>2 daqiqa (120 sek)</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Ovoz va Qo‘shiq tili
                  </label>
                  <select
                    value={formData.language}
                    onChange={(e) => setFormData({ ...formData, language: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm"
                  >
                    <option value="uz">O‘zbekcha</option>
                    <option value="ru">Русский</option>
                    <option value="en">English</option>
                  </select>
                </div>
              </div>
            </div>
          )}

          {currentStep === 4 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  4. Eksport formatlari va YouTube kanallar
                </h3>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <label className="flex items-start gap-3 p-4 rounded-2xl border border-slate-200 dark:border-slate-800 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={formData.formats.includes('16:9')}
                    onChange={(e) => toggleFormat('16:9', e.target.checked)}
                    className="w-4 h-4 mt-0.5 rounded text-indigo-600"
                  />
                  <div>
                    <div className="font-bold text-sm flex items-center gap-1.5">
                      <Tv className="w-4 h-4 text-indigo-500" />
                      <span>16:9 Landshaft</span>
                    </div>
                    <p className="text-xs text-slate-500 mt-1">Full HD YouTube formati.</p>
                  </div>
                </label>

                <label className="flex items-start gap-3 p-4 rounded-2xl border border-slate-200 dark:border-slate-800 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={formData.formats.includes('9:16')}
                    onChange={(e) => toggleFormat('9:16', e.target.checked)}
                    className="w-4 h-4 mt-0.5 rounded text-indigo-600"
                  />
                  <div>
                    <div className="font-bold text-sm flex items-center gap-1.5">
                      <Film className="w-4 h-4 text-pink-500" />
                      <span>9:16 Shorts</span>
                    </div>
                    <p className="text-xs text-slate-500 mt-1">Vertikal Shorts formati.</p>
                  </div>
                </label>
              </div>

              <div className="space-y-2">
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300">
                  Nashr rejimi
                </label>
                <select
                  value={formData.publishMode}
                  onChange={(e) => setFormData({ ...formData, publishMode: e.target.value as UiPublishMode })}
                  className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm"
                >
                  <option value="approval">Inson tasdig‘i bilan (Tavsiya etiladi)</option>
                  <option value="instant">Avtomatik YouTube ga yuklash</option>
                  <option value="scheduled">Rejalashtirilgan nashr</option>
                </select>
              </div>

              {channels.length > 0 && (
                <div className="space-y-2">
                  <div className="text-xs font-bold text-slate-700 dark:text-slate-300">
                    Maqsadli YouTube kanallar
                  </div>
                  <div className="space-y-2">
                    {channels.map((ch) => (
                      <label
                        key={ch.id}
                        className="flex items-center gap-3 p-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs cursor-pointer"
                      >
                        <input
                          type="checkbox"
                          checked={formData.targetChannelIds.includes(ch.id)}
                          onChange={() => toggleChannel(ch.id)}
                          className="w-4 h-4 rounded text-indigo-600"
                        />
                        <Youtube className="w-4 h-4 text-red-500" />
                        <span className="font-bold text-slate-900 dark:text-white">{ch.title}</span>
                      </label>
                    ))}
                  </div>
                </div>
              )}
            </div>
          )}

          {currentStep === 5 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  5. Tasdiqlash va Ishga tushirish
                </h3>
              </div>

              <div className="rounded-2xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800 text-xs">
                <div className="p-3.5 flex justify-between gap-4">
                  <span className="font-semibold text-slate-500">G‘oya:</span>
                  <span className="font-bold text-slate-900 dark:text-white text-right">{formData.prompt}</span>
                </div>
                <div className="p-3.5 flex justify-between">
                  <span className="font-semibold text-slate-500">Formatlar:</span>
                  <span className="font-bold text-slate-900 dark:text-white">{formData.formats.join(', ')}</span>
                </div>
                <div className="p-3.5 flex justify-between">
                  <span className="font-semibold text-slate-500">Nashr rejimi:</span>
                  <span className="font-bold text-slate-900 dark:text-white">
                    {PUBLISH_MODE_MAP[formData.publishMode]}
                  </span>
                </div>
                <div className="p-3.5 flex justify-between bg-indigo-50/50 dark:bg-indigo-950/40">
                  <span className="font-bold text-indigo-700 dark:text-indigo-300">Band qilinadigan kredit:</span>
                  <span className="font-black text-indigo-600 dark:text-indigo-400 text-sm">{quotedCredits} kredit</span>
                </div>
              </div>

              <label className="flex items-center gap-3 p-3 rounded-xl border border-slate-200 dark:border-slate-800 cursor-pointer">
                <input
                  type="checkbox"
                  checked={formData.reviewScriptFirst}
                  onChange={(e) => setFormData({ ...formData, reviewScriptFirst: e.target.checked })}
                  className="w-4 h-4 rounded text-indigo-600"
                />
                <span className="text-xs font-bold text-slate-900 dark:text-white">
                  Renderdan oldin ssenariyni ko‘rib chiqish va tasdiqlash
                </span>
              </label>
            </div>
          )}

          {/* Bottom Actions */}
          <div className="mt-8 pt-6 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between">
            {currentStep > 1 ? (
              <button
                type="button"
                onClick={handleBack}
                disabled={loading}
                className="flex items-center gap-2 px-5 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-bold text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800"
              >
                <ArrowLeft className="w-4 h-4" />
                <span>Orqaga</span>
              </button>
            ) : (
              <div />
            )}

            {currentStep < 5 ? (
              <button
                type="button"
                onClick={handleNext}
                className="flex items-center gap-2 px-6 py-2.5 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold shadow transition-colors"
              >
                <span>Keyingisi</span>
                <ArrowRight className="w-4 h-4" />
              </button>
            ) : (
              <button
                type="button"
                onClick={handleSubmit}
                disabled={loading}
                className="flex items-center gap-2 px-8 py-3 rounded-2xl bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white text-sm font-black shadow-lg shadow-pink-500/25 hover:scale-105 active:scale-95 transition-all disabled:opacity-50"
              >
                {loading ? (
                  <span>Ishga tushirilmoqda...</span>
                ) : (
                  <>
                    <Sparkles className="w-4 h-4" />
                    <span>Multfilmni yaratishni boshlash</span>
                  </>
                )}
              </button>
            )}
          </div>
        </div>
      </div>
    </AppLayout>
  );
};
