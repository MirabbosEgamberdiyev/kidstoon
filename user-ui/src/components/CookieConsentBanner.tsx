import React, { useState, useEffect } from 'react';
import { ShieldCheck, Cookie, Settings2, Check, X } from 'lucide-react';
import { Link } from 'react-router-dom';

export interface CookiePreferences {
  necessary: boolean;
  analytics: boolean;
  marketing: boolean;
  timestamp: string;
}

const STORAGE_KEY = 'kidstoon_cookie_consent_v1';

export const CookieConsentBanner: React.FC = () => {
  const [visible, setVisible] = useState(false);
  const [showModal, setShowModal] = useState(false);
  const [analytics, setAnalytics] = useState(false);
  const [marketing, setMarketing] = useState(false);

  useEffect(() => {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (!saved) {
      setVisible(true);
    } else {
      try {
        const parsed: CookiePreferences = JSON.parse(saved);
        if (parsed.analytics) {
          (window as any).__kidstoon_analytics_enabled = true;
        }
      } catch (e) {
        setVisible(true);
      }
    }

    // Custom event listener for re-opening preferences
    const handleReopen = () => {
      const saved = localStorage.getItem(STORAGE_KEY);
      if (saved) {
        try {
          const parsed: CookiePreferences = JSON.parse(saved);
          setAnalytics(parsed.analytics);
          setMarketing(parsed.marketing);
        } catch (e) {}
      }
      setShowModal(true);
    };

    window.addEventListener('kidstoon_open_cookie_settings', handleReopen);
    return () => window.removeEventListener('kidstoon_open_cookie_settings', handleReopen);
  }, []);

  const savePreferences = (analyticsAllowed: boolean, marketingAllowed: boolean) => {
    const prefs: CookiePreferences = {
      necessary: true,
      analytics: analyticsAllowed,
      marketing: marketingAllowed,
      timestamp: new Date().toISOString(),
    };
    localStorage.setItem(STORAGE_KEY, JSON.stringify(prefs));
    (window as any).__kidstoon_analytics_enabled = analyticsAllowed;
    setVisible(false);
    setShowModal(false);
  };

  const handleAcceptAll = () => savePreferences(true, true);
  const handleRejectNonEssential = () => savePreferences(false, false);
  const handleSaveCustom = () => savePreferences(analytics, marketing);

  if (!visible && !showModal) {
    return null;
  }

  return (
    <>
      {/* Floating Bottom Banner */}
      {visible && !showModal && (
        <div className="fixed bottom-4 left-4 right-4 md:left-8 md:right-8 lg:left-auto lg:right-8 lg:max-w-xl z-50 animate-in fade-in slide-in-from-bottom duration-300">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl p-5 shadow-2xl backdrop-blur-md">
            <div className="flex items-start gap-4">
              <div className="p-2.5 rounded-xl bg-amber-500/10 text-amber-500 shrink-0">
                <Cookie className="w-6 h-6" />
              </div>
              <div className="flex-1">
                <h3 className="font-bold text-slate-900 dark:text-white text-sm">
                  Cookie va Maxfiylik sozlamalari
                </h3>
                <p className="mt-1 text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
                  KidsToon Studio platformasi xavfsizlik va xizmat sifatini ta'minlash uchun cookie fayllardan foydalanadi. O'zbekiston Respublikasining "Shaxsiy ma'lumotlar to'g'risida"gi Qonuni va GDPR talablariga muvofiq, analitik cookie'lar faqat sizning roziligingiz bilan ishga tushiriladi.{' '}
                  <Link to="/privacy" className="text-indigo-600 dark:text-indigo-400 font-semibold underline">
                    Maxfiylik siyosati
                  </Link>
                </p>
                <div className="mt-4 flex flex-wrap items-center gap-2">
                  <button
                    onClick={handleAcceptAll}
                    className="px-4 py-2 text-xs font-bold rounded-xl bg-indigo-600 text-white hover:bg-indigo-700 transition-colors shadow-sm"
                  >
                    Barchasini qabul qilish
                  </button>
                  <button
                    onClick={handleRejectNonEssential}
                    className="px-4 py-2 text-xs font-semibold rounded-xl bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700 transition-colors"
                  >
                    Faqat zaruriylar
                  </button>
                  <button
                    onClick={() => setShowModal(true)}
                    className="px-3 py-2 text-xs font-medium rounded-xl text-slate-500 hover:text-slate-900 dark:hover:text-white transition-colors flex items-center gap-1.5"
                  >
                    <Settings2 className="w-3.5 h-3.5" />
                    Sozlash
                  </button>
                </div>
              </div>
            </div>
          </div>
        </div>
      )}

      {/* Detailed Customization Modal */}
      {showModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/60 backdrop-blur-sm animate-in fade-in duration-200">
          <div className="bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 rounded-2xl max-w-lg w-full p-6 shadow-2xl space-y-5">
            <div className="flex items-center justify-between border-b border-slate-100 dark:border-slate-800 pb-3">
              <div className="flex items-center gap-2.5">
                <ShieldCheck className="w-5 h-5 text-indigo-600" />
                <h3 className="font-bold text-slate-900 dark:text-white text-base">
                  Cookie sozlamalarini boshqarish
                </h3>
              </div>
              <button
                onClick={() => setShowModal(false)}
                className="p-1.5 rounded-lg text-slate-400 hover:text-slate-600 dark:hover:text-slate-200 hover:bg-slate-100 dark:hover:bg-slate-800"
              >
                <X className="w-4 h-4" />
              </button>
            </div>

            <div className="space-y-4 max-h-[60vh] overflow-y-auto pr-1">
              {/* Category 1: Strictly Necessary */}
              <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-slate-800/50 border border-slate-200 dark:border-slate-800">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-xs text-slate-900 dark:text-white">
                    Zaruriy cookie'lar (Majburiy)
                  </span>
                  <span className="text-[11px] font-bold text-indigo-600 dark:text-indigo-400 bg-indigo-50 dark:bg-indigo-950/50 px-2 py-0.5 rounded-full">
                    Doimo faol
                  </span>
                </div>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  Autentifikatsiya, xavfsizlik, CSRF himoyasi va sessiyani boshqarish uchun texnik jihatdan zarur bo'lgan cookie fayllar. O'chirib bo'lmaydi.
                </p>
              </div>

              {/* Category 2: Analytics */}
              <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-slate-800/50 border border-slate-200 dark:border-slate-800">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-xs text-slate-900 dark:text-white">
                    Analitika va unumdorlik cookie'lari
                  </span>
                  <label className="relative inline-flex items-center cursor-pointer">
                    <input
                      type="checkbox"
                      checked={analytics}
                      onChange={(e) => setAnalytics(e.target.checked)}
                      className="sr-only peer"
                    />
                    <div className="w-9 h-5 bg-slate-200 peer-focus:outline-none rounded-full peer dark:bg-slate-700 peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-4 after:w-4 after:transition-all peer-checked:bg-indigo-600"></div>
                  </label>
                </div>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  Saytdan qanday foydalanilayotganini tushunish, xatoliklarni aniqlash va yuklanish tezligini oshirish uchun anonim telemetriya yig'ishga ruxsat beradi.
                </p>
              </div>

              {/* Category 3: Marketing */}
              <div className="p-3.5 rounded-xl bg-slate-50 dark:bg-slate-800/50 border border-slate-200 dark:border-slate-800">
                <div className="flex items-center justify-between">
                  <span className="font-semibold text-xs text-slate-900 dark:text-white">
                    Tavsiyalar va marketing cookie'lari
                  </span>
                  <label className="relative inline-flex items-center cursor-pointer">
                    <input
                      type="checkbox"
                      checked={marketing}
                      onChange={(e) => setMarketing(e.target.checked)}
                      className="sr-only peer"
                    />
                    <div className="w-9 h-5 bg-slate-200 peer-focus:outline-none rounded-full peer dark:bg-slate-700 peer-checked:after:translate-x-full peer-checked:after:border-white after:content-[''] after:absolute after:top-[2px] after:left-[2px] after:bg-white after:border-slate-300 after:border after:rounded-full after:h-4 after:w-4 after:transition-all peer-checked:bg-indigo-600"></div>
                  </label>
                </div>
                <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
                  Yangi multfilm andozalari, aksiyalar va foydalanuvchi qiziqishlariga mos funksiyalarni ko'rsatish uchun foydalaniladi.
                </p>
              </div>
            </div>

            <div className="flex items-center justify-end gap-2 pt-2 border-t border-slate-100 dark:border-slate-800">
              <button
                onClick={handleRejectNonEssential}
                className="px-4 py-2 text-xs font-semibold rounded-xl bg-slate-100 dark:bg-slate-800 text-slate-700 dark:text-slate-300 hover:bg-slate-200 dark:hover:bg-slate-700 transition-colors"
              >
                Faqat zaruriylar
              </button>
              <button
                onClick={handleSaveCustom}
                className="px-4 py-2 text-xs font-bold rounded-xl bg-indigo-600 text-white hover:bg-indigo-700 transition-colors shadow-sm flex items-center gap-1.5"
              >
                <Check className="w-3.5 h-3.5" />
                Tanlovni saqlash
              </button>
            </div>
          </div>
        </div>
      )}
    </>
  );
};
