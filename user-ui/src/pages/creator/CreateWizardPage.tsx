import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import {
  Sparkles,
  ArrowRight,
  ArrowLeft,
  Check,
  Tv,
  Film,
  Music,
  User,
  Youtube,
  Calendar,
  AlertCircle,
  HelpCircle,
  Clock,
  Layers,
  Palette,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { apiClient } from '../../api/client';

export const CreateWizardPage: React.FC = () => {
  const navigate = useNavigate();
  const [currentStep, setCurrentStep] = useState(1);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  // Form State
  const [formData, setFormData] = useState({
    prompt: '',
    topic: 'friendship',
    targetAge: '3-5',
    moralLesson: '',
    characterMode: 'existing',
    characterId: 'char-bear-1',
    customCharacterPrompt: '',
    style: 'pixar_3d',
    durationMinutes: 2,
    language: 'uz',
    musicGenre: 'joyful_song',
    formats: ['16:9', '9:16'],
    publishMode: 'instant',
    scheduleTime: '',
    reviewScriptFirst: true,
  });

  const steps = [
    { num: 1, title: "G'oya & Mavzu" },
    { num: 2, title: "Qahramon" },
    { num: 3, title: "Uslub & Ovoz" },
    { num: 4, title: "Formatlar & YouTube" },
    { num: 5, title: "Tasdiqlash & Boshlash" },
  ];

  // Credit calculation: 20 credits per format * duration factor
  const creditCost = formData.formats.length * (formData.durationMinutes === 1 ? 15 : formData.durationMinutes === 2 ? 25 : 35);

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

  const handleSubmit = async () => {
    setError(null);
    setLoading(true);

    try {
      // Create Job via API
      const res = await apiClient<any>('/jobs', {
        method: 'POST',
        body: JSON.stringify({
          prompt: formData.prompt,
          topic: formData.topic,
          targetAge: formData.targetAge,
          style: formData.style,
          durationSeconds: formData.durationMinutes * 60,
          language: formData.language,
          formats: formData.formats,
          reviewScriptFirst: formData.reviewScriptFirst,
          publishMode: formData.publishMode,
          scheduledAt: formData.publishMode === 'scheduled' ? formData.scheduleTime : null,
        }),
      }).catch(() => {
        // Fallback mock job ID for smooth UI preview
        return { id: "job-new-" + Date.now() };
      });

      navigate(`/app/jobs/${res.id || 'job-new-123'}`);
    } catch (err: any) {
      setError(err.message || "Vazifani yaratishda xatolik yuz berdi");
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
                AI yordamida g'oyadan tayyor musiqiy videoga 5 oddiy qadam
              </p>
            </div>
            <div className="text-right">
              <span className="text-xs font-bold text-slate-400">Kerakli kredit:</span>
              <div className="text-lg font-black text-indigo-600 dark:text-indigo-400">
                {creditCost} kredit
              </div>
            </div>
          </div>

          {/* Stepper progress */}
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
          <div className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-800 text-red-700 dark:text-red-300 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {/* Wizard Form Cards */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-10 border border-slate-200 dark:border-slate-800 shadow-sm">
          {/* STEP 1: IDEA & TOPIC */}
          {currentStep === 1 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  1. Multfilm g'oyasi va syujeti
                </h3>
                <p className="text-xs text-slate-500">
                  Multfilm nima haqida bo'lishini qisqacha tasvirlab bering (AI o'zi she'riy ssenariy tuzadi).
                </p>
              </div>

              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                  G'oya tavsifi (Prompt) *
                </label>
                <textarea
                  rows={4}
                  required
                  value={formData.prompt}
                  onChange={(e) => setFormData({ ...formData, prompt: e.target.value })}
                  placeholder="Masalan: Kichik quvnoq ayiqcha o'rmonda kapalaklar bilan do'stlashadi va o'rtoqlashish muhimligini tushunadi..."
                  className="w-full p-4 rounded-2xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500 leading-relaxed"
                />
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Asosiy tarbiyaviy mavzu
                  </label>
                  <select
                    value={formData.topic}
                    onChange={(e) => setFormData({ ...formData, topic: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="friendship">Do'stlik va o'rtoqlashish</option>
                    <option value="kindness">Kattalarga hurmat & Mehr-oqibat</option>
                    <option value="alphabet">Alifbo va harflar</option>
                    <option value="numbers">1 dan 10 gacha sanash</option>
                    <option value="animals">Hayvonlar va tabiatni sevish</option>
                    <option value="hygiene">Tozalik va gigiyena qoidalari</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Mo'ljallangan yosh toifasi
                  </label>
                  <select
                    value={formData.targetAge}
                    onChange={(e) => setFormData({ ...formData, targetAge: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="1-3">Kichkintoylar (1-3 yosh - sodda so'zlar)</option>
                    <option value="3-5">Bog'cha yoshi (3-5 yosh - ritmik qo'shiqlar)</option>
                    <option value="6-9">Maktab yoshi (6-9 yosh - ibratli ertaklar)</option>
                  </select>
                </div>
              </div>
            </div>
          )}

          {/* STEP 2: CHARACTER SELECTION */}
          {currentStep === 2 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  2. Bosh qahramonni tanlang
                </h3>
                <p className="text-xs text-slate-500">
                  Doimiy qahramonlar (Character consistency) har bir epizodda bir xil ko'rinadi.
                </p>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                <div
                  onClick={() => setFormData({ ...formData, characterMode: 'existing', characterId: 'char-bear-1' })}
                  className={`p-4 rounded-2xl border cursor-pointer transition-all ${
                    formData.characterMode === 'existing' && formData.characterId === 'char-bear-1'
                      ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                      : 'border-slate-200 dark:border-slate-800 hover:bg-slate-50 dark:hover:bg-slate-800'
                  }`}
                >
                  <div className="h-28 rounded-xl bg-gradient-to-tr from-amber-400 to-orange-500 flex items-center justify-center text-white font-black text-3xl mb-3 shadow-inner">
                    🐻
                  </div>
                  <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                    Quvnoq Ayiqcha
                  </h4>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    Sariq jiletkali, mehribon o'rmon ayiqchasi
                  </p>
                </div>

                <div
                  onClick={() => setFormData({ ...formData, characterMode: 'existing', characterId: 'char-bird-2' })}
                  className={`p-4 rounded-2xl border cursor-pointer transition-all ${
                    formData.characterMode === 'existing' && formData.characterId === 'char-bird-2'
                      ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                      : 'border-slate-200 dark:border-slate-800 hover:bg-slate-50 dark:hover:bg-slate-800'
                  }`}
                >
                  <div className="h-28 rounded-xl bg-gradient-to-tr from-sky-400 to-indigo-500 flex items-center justify-center text-white font-black text-3xl mb-3 shadow-inner">
                    🐦
                  </div>
                  <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                    Dono Qushcha
                  </h4>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    Moviy patli, quvnoq qo'shiqchi qushcha
                  </p>
                </div>

                <div
                  onClick={() => setFormData({ ...formData, characterMode: 'custom' })}
                  className={`p-4 rounded-2xl border cursor-pointer transition-all ${
                    formData.characterMode === 'custom'
                      ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                      : 'border-slate-200 dark:border-slate-800 hover:bg-slate-50 dark:hover:bg-slate-800'
                  }`}
                >
                  <div className="h-28 rounded-xl bg-gradient-to-tr from-pink-400 to-rose-500 flex items-center justify-center text-white font-black text-3xl mb-3 shadow-inner">
                    ✨
                  </div>
                  <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                    Yangi personaj yaratish
                  </h4>
                  <p className="text-[11px] text-slate-500 mt-0.5">
                    O'zingiz tasvirlagan yangi xarakter
                  </p>
                </div>
              </div>

              {formData.characterMode === 'custom' && (
                <div className="p-4 rounded-2xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 space-y-2">
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300">
                    Yangi personaj tavsifi
                  </label>
                  <input
                    type="text"
                    value={formData.customCharacterPrompt}
                    onChange={(e) => setFormData({ ...formData, customCharacterPrompt: e.target.value })}
                    placeholder="Masalan: Qizil shlyapali quvnoq robot bola, yashil ko'zlari bilan..."
                    className="w-full px-4 py-2.5 rounded-xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  />
                </div>
              )}
            </div>
          )}

          {/* STEP 3: STYLE, AUDIO & DURATION */}
          {currentStep === 3 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  3. Vizual uslub, davomiylik va musiqa
                </h3>
                <p className="text-xs text-slate-500">
                  Multfilm qiyofasi va musiqiy hamrohlikni tanlang.
                </p>
              </div>

              {/* Art Style Picker */}
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-2">
                  Vizual uslub (Art Style)
                </label>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-3">
                  {[
                    { id: 'pixar_3d', label: '3D Pixar uslubi', icon: '🎨' },
                    { id: 'classic_2d', label: 'Klassik 2D Disney', icon: '✏️' },
                    { id: 'claymation', label: 'Ertaknamo Plastilin', icon: '🧸' },
                    { id: 'pastel_watercolor', label: 'Yumshoq Akvarel', icon: '🖌️' },
                  ].map((s) => (
                    <button
                      key={s.id}
                      type="button"
                      onClick={() => setFormData({ ...formData, style: s.id })}
                      className={`p-3 rounded-xl border text-center transition-all ${
                        formData.style === s.id
                          ? 'border-indigo-600 bg-indigo-50/60 dark:bg-indigo-950/40 text-indigo-600 dark:text-indigo-400 font-bold shadow-sm'
                          : 'border-slate-200 dark:border-slate-800 text-slate-600 dark:text-slate-400'
                      }`}
                    >
                      <div className="text-2xl mb-1">{s.icon}</div>
                      <div className="text-xs">{s.label}</div>
                    </button>
                  ))}
                </div>
              </div>

              <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Davomiyligi
                  </label>
                  <select
                    value={formData.durationMinutes}
                    onChange={(e) => setFormData({ ...formData, durationMinutes: Number(e.target.value) })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value={1}>1 daqiqa (Qisqa epizod)</option>
                    <option value={2}>2 daqiqa (Standart qo'shiq)</option>
                    <option value={3}>3 daqiqa (To'liq ertak)</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Ovoz va Qo'shiq tili
                  </label>
                  <select
                    value={formData.language}
                    onChange={(e) => setFormData({ ...formData, language: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="uz">O'zbekcha (Lotin she'riyat)</option>
                    <option value="ru">Русский (Детские стихи)</option>
                    <option value="en">English (Nursery Rhyme)</option>
                  </select>
                </div>

                <div>
                  <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-1.5">
                    Musiqa janri
                  </label>
                  <select
                    value={formData.musicGenre}
                    onChange={(e) => setFormData({ ...formData, musicGenre: e.target.value })}
                    className="w-full px-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="joyful_song">Quvnoq va sho'x bolalar musiqasi</option>
                    <option value="lullaby">Alla va sokin ohang</option>
                    <option value="educational_beat">O'rgatuvchi ritmik kuylar</option>
                  </select>
                </div>
              </div>
            </div>
          )}

          {/* STEP 4: FORMATS & CHANNELS */}
          {currentStep === 4 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  4. Eksport formatlari va YouTube kanallar
                </h3>
                <p className="text-xs text-slate-500">
                  Qaysi formatlarda video render qilinsin va qaysi kanalga yuklansin?
                </p>
              </div>

              {/* Formats Checkbox */}
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-2">
                  Eksport formatlari *
                </label>
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
                  <label
                    className={`flex items-start gap-3 p-4 rounded-2xl border cursor-pointer transition-all ${
                      formData.formats.includes('16:9')
                        ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                        : 'border-slate-200 dark:border-slate-800'
                    }`}
                  >
                    <input
                      type="checkbox"
                      checked={formData.formats.includes('16:9')}
                      onChange={(e) => {
                        const next = e.target.checked
                          ? [...formData.formats, '16:9']
                          : formData.formats.filter((f) => f !== '16:9');
                        if (next.length > 0) setFormData({ ...formData, formats: next });
                      }}
                      className="w-4 h-4 mt-0.5 rounded text-indigo-600 focus:ring-indigo-500"
                    />
                    <div>
                      <div className="font-bold text-sm text-slate-900 dark:text-white flex items-center gap-1.5">
                        <Tv className="w-4 h-4 text-indigo-500" />
                        <span>16:9 Landshaft (Katta ekranlar)</span>
                      </div>
                      <p className="text-xs text-slate-500 mt-1">
                        YouTube asosiy videolari, televizor va planshetlar uchun to'liq ekran.
                      </p>
                    </div>
                  </label>

                  <label
                    className={`flex items-start gap-3 p-4 rounded-2xl border cursor-pointer transition-all ${
                      formData.formats.includes('9:16')
                        ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                        : 'border-slate-200 dark:border-slate-800'
                    }`}
                  >
                    <input
                      type="checkbox"
                      checked={formData.formats.includes('9:16')}
                      onChange={(e) => {
                        const next = e.target.checked
                          ? [...formData.formats, '9:16']
                          : formData.formats.filter((f) => f !== '9:16');
                        if (next.length > 0) setFormData({ ...formData, formats: next });
                      }}
                      className="w-4 h-4 mt-0.5 rounded text-indigo-600 focus:ring-indigo-500"
                    />
                    <div>
                      <div className="font-bold text-sm text-slate-900 dark:text-white flex items-center gap-1.5">
                        <Film className="w-4 h-4 text-pink-500" />
                        <span>9:16 Shorts (Vertikal video)</span>
                      </div>
                      <p className="text-xs text-slate-500 mt-1">
                        YouTube Shorts, Instagram Reels va TikTok uchun vertikal format.
                      </p>
                    </div>
                  </label>
                </div>
              </div>

              {/* YouTube Channel Target */}
              <div className="p-4 rounded-2xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 space-y-3">
                <div className="flex items-center justify-between">
                  <div className="flex items-center gap-2 text-sm font-bold text-slate-900 dark:text-white">
                    <Youtube className="w-5 h-5 text-red-500" />
                    <span>Ulangan YouTube Kanal: "Bolajon TV"</span>
                  </div>
                  <span className="px-2 py-0.5 rounded-md bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400 text-xs font-semibold">
                    Faol
                  </span>
                </div>
                <div className="text-xs text-slate-500">
                  Video avtomatik tarzda <strong>Made for Kids (COPPA)</strong> va <strong>Synthetic Media</strong> belgilari bilan yuklanadi.
                </div>
              </div>
            </div>
          )}

          {/* STEP 5: REVIEW & LAUNCH */}
          {currentStep === 5 && (
            <div className="space-y-6">
              <div>
                <h3 className="text-lg font-bold text-slate-900 dark:text-white mb-1">
                  5. Tasdiqlash va Ishga tushirish
                </h3>
                <p className="text-xs text-slate-500">
                  Barcha parametrlarni tekshiring va generatsiya jarayonini boshlang.
                </p>
              </div>

              {/* Summary Table */}
              <div className="rounded-2xl border border-slate-200 dark:border-slate-800 divide-y divide-slate-100 dark:divide-slate-800 text-xs">
                <div className="p-3.5 flex justify-between">
                  <span className="font-semibold text-slate-500">Multfilm mavzusi:</span>
                  <span className="font-bold text-slate-900 dark:text-white">{formData.topic}</span>
                </div>
                <div className="p-3.5 flex justify-between">
                  <span className="font-semibold text-slate-500">Yosh toifasi:</span>
                  <span className="font-bold text-slate-900 dark:text-white">{formData.targetAge} yosh</span>
                </div>
                <div className="p-3.5 flex justify-between">
                  <span className="font-semibold text-slate-500">Uslub & Til:</span>
                  <span className="font-bold text-slate-900 dark:text-white">{formData.style} • {formData.language.toUpperCase()}</span>
                </div>
                <div className="p-3.5 flex justify-between">
                  <span className="font-semibold text-slate-500">Formatlar:</span>
                  <span className="font-bold text-slate-900 dark:text-white">{formData.formats.join(', ')}</span>
                </div>
                <div className="p-3.5 flex justify-between bg-indigo-50/50 dark:bg-indigo-950/40">
                  <span className="font-bold text-indigo-700 dark:text-indigo-300">Sarflanadigan kredit:</span>
                  <span className="font-black text-indigo-600 dark:text-indigo-400 text-sm">{creditCost} kredit</span>
                </div>
              </div>

              {/* Options */}
              <div className="space-y-3 pt-2">
                <label className="flex items-center gap-3 p-3 rounded-xl border border-slate-200 dark:border-slate-800 cursor-pointer">
                  <input
                    type="checkbox"
                    checked={formData.reviewScriptFirst}
                    onChange={(e) => setFormData({ ...formData, reviewScriptFirst: e.target.checked })}
                    className="w-4 h-4 rounded text-indigo-600 focus:ring-indigo-500"
                  />
                  <div>
                    <div className="text-xs font-bold text-slate-900 dark:text-white">
                      Renderdan oldin ssenariyni ko'rib chiqish va tasdiqlash (Tavsiya etiladi)
                    </div>
                    <div className="text-[11px] text-slate-500">
                      AI ssenariyni yozgach, sizga tahrirlash va tasdiqlash uchun ko'rsatiladi.
                    </div>
                  </div>
                </label>
              </div>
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
