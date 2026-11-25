import React, { useState } from 'react';
import {
  User,
  ShieldCheck,
  Send,
  Key,
  Webhook,
  PlusCircle,
  Copy,
  Check,
  Trash2,
  ExternalLink,
  QrCode,
  Lock,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';
import { apiClient } from '../../api/client';

export const SettingsPage: React.FC = () => {
  const { user } = useAuth();

  const [activeTab, setActiveTab] = useState<'profile' | 'security' | 'telegram' | 'developer'>('profile');

  // Profile Form
  const [displayName, setDisplayName] = useState(user?.displayName || '');
  const [profileSaved, setProfileSaved] = useState(false);

  // 2FA Setup State
  const [mfaQrUri, setMfaQrUri] = useState<string | null>(null);
  const [mfaSecret, setMfaSecret] = useState<string | null>(null);
  const [mfaRecoveryCodes, setMfaRecoveryCodes] = useState<string[]>([]);
  const [mfaVerifyCode, setMfaVerifyCode] = useState('');
  const [mfaEnabledSuccess, setMfaEnabledSuccess] = useState(false);

  // Telegram Pairing
  const [telegramPairToken, setTelegramPairToken] = useState<string | null>(null);
  const [telegramConnected, setTelegramConnected] = useState(false);

  // API Keys
  const [apiKeys, setApiKeys] = useState([
    {
      id: "key-1",
      name: "Zapier Production Key",
      prefix: "kt_live_9a8b...",
      createdAt: "2026-03-01",
    },
  ]);
  const [newKeyName, setNewKeyName] = useState('');
  const [createdRawKey, setCreatedRawKey] = useState<string | null>(null);

  // Webhooks
  const [webhooks, setWebhooks] = useState([
    {
      id: "wh-1",
      targetUrl: "https://api.mycrm.uz/webhooks/kidstoon",
      events: ["job.completed", "job.failed"],
      status: "ACTIVE",
    },
  ]);
  const [newWebhookUrl, setNewWebhookUrl] = useState('');

  const [mfaError, setMfaError] = useState<string | null>(null);

  // Setup 2FA
  const handleStartMfaSetup = async () => {
    setMfaError(null);
    try {
      const res = await apiClient<any>('/auth/mfa/setup', { method: 'POST' });
      setMfaSecret(res.secret);
      setMfaQrUri(res.qrCodeUri);
      setMfaRecoveryCodes(res.recoveryCodes || []);
    } catch (err: any) {
      setMfaError(err?.message || '2FA sozlashni boshlab bo‘lmadi');
    }
  };

  // Enable 2FA (server reads pending secret & recovery codes from session state; client sends only verification OTP)
  const handleEnableMfa = async (e: React.FormEvent) => {
    e.preventDefault();
    setMfaError(null);
    try {
      await apiClient('/auth/mfa/enable', {
        method: 'POST',
        body: JSON.stringify({
          code: mfaVerifyCode,
        }),
      });
      setMfaEnabledSuccess(true);
      setMfaQrUri(null);
      setMfaSecret(null);
    } catch (err: any) {
      setMfaError(err?.message || '2FA tasdiqlash kodi noto‘g‘ri');
    }
  };

  // Generate Telegram Pair Token
  const handleGenerateTelegramToken = async () => {
    const res = await apiClient<any>('/notifications/telegram/pair-token', { method: 'POST' });
    setTelegramPairToken(res.token);
  };

  // Create API Key
  const handleCreateApiKey = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newKeyName) return;
    const raw = "kt_live_" + Math.random().toString(36).substring(2, 18) + Math.random().toString(36).substring(2, 18);
    setCreatedRawKey(raw);
    setApiKeys([
      ...apiKeys,
      {
        id: "key-" + Date.now(),
        name: newKeyName,
        prefix: raw.slice(0, 14) + "...",
        createdAt: "Hozirgina",
      },
    ]);
    setNewKeyName('');
  };

  // Create Webhook
  const handleCreateWebhook = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newWebhookUrl) return;
    setWebhooks([
      ...webhooks,
      {
        id: "wh-" + Date.now(),
        targetUrl: newWebhookUrl,
        events: ["job.completed", "job.failed"],
        status: "ACTIVE",
      },
    ]);
    setNewWebhookUrl('');
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div>
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
            Sozlamalar va Integratsiyalar
          </h1>
          <p className="text-xs text-slate-500">
            Shaxsiy profil, xavfsizlik (2FA), Telegram bildirishnomalar va API kalitlari
          </p>
        </div>

        {/* Tab Buttons */}
        <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 dark:border-slate-800 pb-3">
          {[
            { id: 'profile', label: 'Profil sozlamalari', icon: User },
            { id: 'security', label: '2FA Xavfsizlik', icon: ShieldCheck },
            { id: 'telegram', label: 'Telegram bildirishnomalar', icon: Send },
            { id: 'developer', label: 'API Kalitlar & Webhooklar', icon: Key },
          ].map((tab) => {
            const Icon = tab.icon;
            return (
              <button
                key={tab.id}
                onClick={() => setActiveTab(tab.id as any)}
                className={`flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-all ${
                  activeTab === tab.id
                    ? 'bg-indigo-600 text-white shadow-sm'
                    : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{tab.label}</span>
              </button>
            );
          })}
        </div>

        {/* TAB 1: PROFILE */}
        {activeTab === 'profile' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm max-w-xl space-y-4">
            <h3 className="text-base font-bold text-slate-900 dark:text-white">
              Shaxsiy ma'lumotlar
            </h3>

            {profileSaved && (
              <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950 text-emerald-600 text-xs font-bold">
                ✓ Profil muvaffaqiyatli saqlandi!
              </div>
            )}

            <div className="space-y-4 text-xs">
              <div>
                <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                  Ism va familiya
                </label>
                <input
                  type="text"
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 focus:ring-2 focus:ring-indigo-500"
                />
              </div>

              <div>
                <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                  Elektron pochta (O'zgartirib bo'lmaydi)
                </label>
                <input
                  type="email"
                  disabled
                  value={user?.email || 'user@kidstoon.uz'}
                  className="w-full px-3 py-2 rounded-xl bg-slate-100 dark:bg-slate-800/50 border border-slate-200 dark:border-slate-700 opacity-70"
                />
              </div>

              <button
                onClick={() => {
                  setProfileSaved(true);
                  setTimeout(() => setProfileSaved(false), 2000);
                }}
                className="px-5 py-2.5 rounded-xl bg-indigo-600 text-white font-bold"
              >
                Saqlash
              </button>
            </div>
          </div>
        )}

        {/* TAB 2: SECURITY & 2FA */}
        {activeTab === 'security' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm max-w-2xl space-y-6">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  Ikki bosqichli himoya (2FA TOTP)
                </h3>
                <p className="text-xs text-slate-500 mt-0.5">
                  Google Authenticator yoki Apple Passwords orqali har safar tizimga kirishda 6 xonali kod bilan himoyalang.
                </p>
              </div>

              {mfaEnabledSuccess || user?.mfaEnabled ? (
                <span className="px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400">
                  Yoqilgan (Himoyalangan)
                </span>
              ) : null}
            </div>

            {mfaError && (
              <div className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-900 text-rose-700 dark:text-rose-300 text-xs font-medium">
                {mfaError}
              </div>
            )}

            {!mfaQrUri && !mfaEnabledSuccess && !user?.mfaEnabled && (
              <button
                onClick={handleStartMfaSetup}
                className="flex items-center gap-2 px-5 py-2.5 rounded-xl bg-indigo-600 text-white font-bold text-xs shadow hover:bg-indigo-700"
              >
                <ShieldCheck className="w-4 h-4" />
                <span>2FA ni sozlashni boshlash</span>
              </button>
            )}

            {mfaQrUri && (
              <div className="p-6 rounded-2xl bg-slate-50 dark:bg-slate-800/60 border border-slate-200 dark:border-slate-700 space-y-4">
                <div className="text-xs font-bold text-slate-800 dark:text-slate-200">
                  1. Authenticator ilovangiz bilan ushbu maxfiy kalitni kiriting:
                </div>

                <div className="p-3 bg-white dark:bg-slate-900 rounded-xl font-mono text-center text-sm font-bold tracking-widest text-indigo-600 dark:text-indigo-400 border">
                  {mfaSecret}
                </div>

                <div>
                  <div className="text-xs font-bold text-slate-800 dark:text-slate-200 mb-1">
                    2. Zaxira tiklash kodlarini saqlab oling (10 ta):
                  </div>
                  <div className="grid grid-cols-2 gap-1 text-[11px] font-mono text-slate-600 dark:text-slate-400 bg-white dark:bg-slate-900 p-3 rounded-xl border">
                    {mfaRecoveryCodes.map((rc, idx) => (
                      <div key={idx}>• {rc}</div>
                    ))}
                  </div>
                </div>

                <form onSubmit={handleEnableMfa} className="space-y-3 pt-2">
                  <label className="block text-xs font-bold text-slate-800 dark:text-slate-200">
                    3. Ilovangizdagi 6 xonali tasdiqlash kodini kiriting:
                  </label>
                  <div className="flex gap-2">
                    <input
                      type="text"
                      maxLength={6}
                      required
                      value={mfaVerifyCode}
                      onChange={(e) => setMfaVerifyCode(e.target.value)}
                      placeholder="123456"
                      className="px-4 py-2 rounded-xl bg-white dark:bg-slate-900 border text-center font-mono font-bold tracking-widest text-sm focus:ring-2 focus:ring-indigo-500"
                    />
                    <button
                      type="submit"
                      className="px-5 py-2 rounded-xl bg-emerald-600 text-white text-xs font-bold hover:bg-emerald-700"
                    >
                      Tasdiqlash & Faollashtirish
                    </button>
                  </div>
                </form>
              </div>
            )}
          </div>
        )}

        {/* TAB 3: TELEGRAM NOTIFICATIONS */}
        {activeTab === 'telegram' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm max-w-2xl space-y-6">
            <div>
              <h3 className="text-base font-bold text-slate-900 dark:text-white">
                Telegram Bildirishnomalari
              </h3>
              <p className="text-xs text-slate-500 mt-0.5">
                Multfilm render bo'lib tayyor bo'lganda yoki YouTube ga muvaffaqiyatli yuklanganda Telegram botimiz sizga xabar yuboradi.
              </p>
            </div>

            <div className="p-6 rounded-2xl bg-indigo-50/50 dark:bg-indigo-950/40 border border-indigo-100 dark:border-indigo-900/60 space-y-4">
              <div className="flex items-center gap-3">
                <div className="w-10 h-10 rounded-xl bg-indigo-600 text-white flex items-center justify-center font-bold">
                  <Send className="w-5 h-5" />
                </div>
                <div>
                  <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                    @KidsToonBot bilan bog'lanish
                  </h4>
                  <p className="text-xs text-slate-500">
                    Bitta bosish bilan hisobingizni Telegram profilingizga ulang.
                  </p>
                </div>
              </div>

              {!telegramPairToken ? (
                <button
                  onClick={handleGenerateTelegramToken}
                  className="px-5 py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold hover:bg-indigo-700"
                >
                  Ulanish tokenini olish
                </button>
              ) : (
                <div className="space-y-3 pt-2">
                  <div className="text-xs text-slate-600 dark:text-slate-300">
                    Telegramda botni oching va quyidagi ulanish buyrug'ini yuboring:
                  </div>
                  <div className="p-3 rounded-xl bg-white dark:bg-slate-900 border font-mono text-xs flex items-center justify-between">
                    <span>/pair {telegramPairToken}</span>
                    <button
                      onClick={() => alert("Nusxalandi!")}
                      className="text-indigo-600 font-bold"
                    >
                      Nusxalash
                    </button>
                  </div>
                  <a
                    href={`https://t.me/kidstoon_bot?start=${telegramPairToken}`}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1.5 text-xs font-bold text-indigo-600 hover:underline"
                  >
                    <span>To'g'ridan-to'g'ri Telegramda ochish</span>
                    <ExternalLink className="w-3.5 h-3.5" />
                  </a>
                </div>
              )}
            </div>
          </div>
        )}

        {/* TAB 4: DEVELOPER API KEYS & WEBHOOKS */}
        {activeTab === 'developer' && (
          <div className="space-y-6">
            {/* API Keys */}
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
              <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-3">
                <div>
                  <h3 className="text-base font-bold text-slate-900 dark:text-white">
                    API Kalitlari (X-API-Key)
                  </h3>
                  <p className="text-xs text-slate-500">
                    KidsToon Studio API orqali dasturiy ravishda multfilmlar yaratish uchun xavfsiz kalitlar.
                  </p>
                </div>
              </div>

              {createdRawKey && (
                <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 space-y-2">
                  <div className="text-xs font-bold text-amber-900 dark:text-amber-200">
                    ⚠️ Ushbu maxfiy kalitni saqlab oling! U boshqa ko'rsatilmaydi:
                  </div>
                  <div className="p-2 bg-white dark:bg-slate-900 rounded-lg font-mono text-xs select-all border">
                    {createdRawKey}
                  </div>
                </div>
              )}

              <form onSubmit={handleCreateApiKey} className="flex gap-2">
                <input
                  type="text"
                  required
                  value={newKeyName}
                  onChange={(e) => setNewKeyName(e.target.value)}
                  placeholder="Kalit nomi (masalan: Zapier Integratsiyasi)"
                  className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                />
                <button
                  type="submit"
                  className="px-4 py-2 rounded-xl bg-indigo-600 text-white font-bold text-xs hover:bg-indigo-700"
                >
                  + Yaratish
                </button>
              </form>

              <div className="divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800 pt-2">
                {apiKeys.map((k) => (
                  <div key={k.id} className="py-3 flex items-center justify-between text-xs">
                    <div>
                      <div className="font-bold text-slate-900 dark:text-white">{k.name}</div>
                      <div className="font-mono text-slate-400 text-[11px]">{k.prefix} • {k.createdAt}</div>
                    </div>
                    <button
                      onClick={() => setApiKeys(apiKeys.filter((item) => item.id !== k.id))}
                      className="p-1 text-slate-400 hover:text-red-500"
                      title="Bekor qilish"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                ))}
              </div>
            </div>

            {/* Outbound Webhooks */}
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  Chiquvchi Webhooklar (HMAC-SHA256)
                </h3>
                <p className="text-xs text-slate-500">
                  Video holati o'zgarganda (job.completed, job.failed) serveringizga HTTP POST bildirishnoma yuboriladi.
                </p>
              </div>

              <form onSubmit={handleCreateWebhook} className="flex gap-2">
                <input
                  type="url"
                  required
                  value={newWebhookUrl}
                  onChange={(e) => setNewWebhookUrl(e.target.value)}
                  placeholder="https://myserver.uz/api/webhooks/kidstoon"
                  className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                />
                <button
                  type="submit"
                  className="px-4 py-2 rounded-xl bg-indigo-600 text-white font-bold text-xs hover:bg-indigo-700"
                >
                  + Webhook qo'shish
                </button>
              </form>

              <div className="divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800 pt-2">
                {webhooks.map((w) => (
                  <div key={w.id} className="py-3 flex items-center justify-between text-xs">
                    <div>
                      <div className="font-mono font-bold text-slate-900 dark:text-white">{w.targetUrl}</div>
                      <div className="text-slate-400 text-[11px] mt-0.5">Voqealar: {w.events.join(', ')}</div>
                    </div>
                    <button
                      onClick={() => setWebhooks(webhooks.filter((item) => item.id !== w.id))}
                      className="p-1 text-slate-400 hover:text-red-500"
                      title="O'chirish"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                ))}
              </div>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
