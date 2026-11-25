import React, { useState } from 'react';
import {
  Youtube,
  PlusCircle,
  ExternalLink,
  ShieldCheck,
  CheckCircle2,
  AlertTriangle,
  RotateCw,
  Settings,
  Trash2,
  HelpCircle,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';

export const ChannelsPage: React.FC = () => {
  const [channels, setChannels] = useState([
    {
      id: "ch-1",
      title: "Bolajon TV",
      subscribers: "45,200",
      avatarGradient: "from-red-500 to-amber-500",
      status: "ACTIVE",
      dailyUploadsUsed: 3,
      dailyUploadLimit: 10,
      madeForKidsDefault: true,
      syntheticMediaDefault: true,
      privacyStatus: "PUBLIC",
      defaultLanguage: "uz",
    },
    {
      id: "ch-2",
      title: "KidsToon Shorts",
      subscribers: "12,800",
      avatarGradient: "from-pink-500 to-indigo-600",
      status: "ACTIVE",
      dailyUploadsUsed: 5,
      dailyUploadLimit: 10,
      madeForKidsDefault: true,
      syntheticMediaDefault: true,
      privacyStatus: "PUBLIC",
      defaultLanguage: "uz",
    },
  ]);

  const [connecting, setConnecting] = useState(false);

  const handleConnectGoogle = () => {
    setConnecting(true);
    // Redirect to Google OAuth connect endpoint
    window.location.href = '/api/v1/youtube/oauth/connect';
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              YouTube kanallari
            </h1>
            <p className="text-xs text-slate-500">
              Avtomatik e'lon qilish uchun YouTube kanallaringizni ulang va sozlang
            </p>
          </div>

          <button
            onClick={handleConnectGoogle}
            disabled={connecting}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-red-600 hover:bg-red-700 text-white font-bold text-xs shadow transition-colors disabled:opacity-50"
          >
            <Youtube className="w-4 h-4" />
            <span>{connecting ? 'Ulanmoqda...' : 'YouTube kanalini ulash'}</span>
          </button>
        </div>

        {/* Channels List */}
        <div className="space-y-4">
          {channels.map((channel) => (
            <div
              key={channel.id}
              className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col md:flex-row md:items-center justify-between gap-6"
            >
              <div className="flex items-center gap-4">
                <div
                  className={`w-14 h-14 rounded-2xl bg-gradient-to-tr ${channel.avatarGradient} flex items-center justify-center text-white font-black text-xl shadow-md flex-shrink-0`}
                >
                  <Youtube className="w-7 h-7" />
                </div>
                <div>
                  <div className="flex items-center gap-2">
                    <h3 className="font-bold text-base text-slate-900 dark:text-white">
                      {channel.title}
                    </h3>
                    <span className="px-2 py-0.5 rounded-md bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400 text-[10px] font-bold flex items-center gap-1">
                      <CheckCircle2 className="w-3 h-3" /> Faol
                    </span>
                  </div>
                  <div className="text-xs text-slate-400 mt-1">
                    {channel.subscribers} obunachi • Standart til: {channel.defaultLanguage.toUpperCase()}
                  </div>
                </div>
              </div>

              {/* Quota & Settings */}
              <div className="flex flex-col sm:flex-row sm:items-center gap-6">
                <div>
                  <div className="text-[11px] font-bold text-slate-400 uppercase">
                    Kunlik yuklash kvotasi:
                  </div>
                  <div className="text-sm font-bold text-slate-900 dark:text-white mt-0.5">
                    {channel.dailyUploadsUsed} / {channel.dailyUploadLimit} ta video
                  </div>
                  <div className="w-32 bg-slate-100 dark:bg-slate-800 h-1.5 rounded-full overflow-hidden mt-1">
                    <div
                      className="bg-indigo-600 h-full"
                      style={{ width: `${(channel.dailyUploadsUsed / channel.dailyUploadLimit) * 100}%` }}
                    />
                  </div>
                </div>

                <div className="flex items-center gap-2">
                  <button
                    onClick={() => alert("Kanal standart parametrlari: Made for Kids=true, Synthetic Media=true")}
                    className="p-2.5 rounded-xl border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-800 text-xs font-semibold flex items-center gap-1.5"
                  >
                    <Settings className="w-4 h-4" />
                    <span>Sozlamalar</span>
                  </button>

                  <button
                    onClick={() => {
                      if (confirm("Haqiqatan ham ushbu kanal ulanishini o'chirmoqchimisiz?")) {
                        setChannels(channels.filter((c) => c.id !== channel.id));
                      }
                    }}
                    className="p-2.5 rounded-xl text-red-500 hover:bg-red-50 dark:hover:bg-red-950/30"
                    title="Ulanishni uzish"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>

        {/* YouTube & Google Disclosure Banner */}
        <div className="p-6 rounded-3xl bg-slate-100 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-3 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
          <div className="flex items-center gap-2 font-bold text-slate-900 dark:text-white text-sm">
            <ShieldCheck className="w-4 h-4 text-emerald-500" />
            <span>YouTube API Services va Hisob Ruxsatlari Xavfsizligi</span>
          </div>
          <p>
            KidsToon Studio orqali YouTube ga ulanganingizda, Google hisobingiz paroli saqlanmaydi. Biz faqat xavfsiz OAuth 2.0 tokenlaridan foydalanamiz. Siz istalgan vaqtda{' '}
            <a
              href="https://myaccount.google.com/permissions"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-600 dark:text-indigo-400 font-bold hover:underline inline-flex items-center gap-1"
            >
              Google Security Sozlamalari <ExternalLink className="w-3 h-3" />
            </a>{' '}
            orqali berilgan ruxsatni bekor qilishingiz mumkin.
          </p>
        </div>
      </div>
    </AppLayout>
  );
};
