import React, { useEffect, useState } from 'react';
import {
  User,
  ShieldCheck,
  Send,
  Key,
  Trash2,
  ExternalLink,
  AlertCircle,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';
import { apiClient } from '../../api/client';
import {
  ApiKeyCreatedResponse,
  ApiKeyResponse,
  MfaSetupResponse,
  WebhookResponse,
} from '../../types/api';

type SettingsTab = 'profile' | 'security' | 'telegram' | 'developer';

export const SettingsPage: React.FC = () => {
  const { user, activeTenant } = useAuth();

  const [activeTab, setActiveTab] = useState<SettingsTab>('profile');

  // 2FA Setup State
  const [mfaQrUri, setMfaQrUri] = useState<string | null>(null);
  const [mfaSecret, setMfaSecret] = useState<string | null>(null);
  const [mfaRecoveryCodes, setMfaRecoveryCodes] = useState<string[]>([]);
  const [mfaVerifyCode, setMfaVerifyCode] = useState('');
  const [mfaEnabledSuccess, setMfaEnabledSuccess] = useState(false);
  const [mfaError, setMfaError] = useState<string | null>(null);

  // Telegram Pairing
  const [telegramPairToken, setTelegramPairToken] = useState<string | null>(null);
  const [telegramDeepLink, setTelegramDeepLink] = useState<string | null>(null);
  const [telegramError, setTelegramError] = useState<string | null>(null);
  const [copiedPair, setCopiedPair] = useState(false);

  // API Keys & Webhooks
  const [apiKeys, setApiKeys] = useState<ApiKeyResponse[]>([]);
  const [newKeyName, setNewKeyName] = useState('');
  const [createdRawKey, setCreatedRawKey] = useState<string | null>(null);
  const [webhooks, setWebhooks] = useState<WebhookResponse[]>([]);
  const [newWebhookUrl, setNewWebhookUrl] = useState('');
  const [devError, setDevError] = useState<string | null>(null);

  useEffect(() => {
    if (activeTab !== 'developer') return;
    let active = true;
    const loadDeveloper = async () => {
      setDevError(null);
      try {
        const [keysRes, hooksRes] = await Promise.all([
          apiClient<ApiKeyResponse[]>('/api-keys'),
          apiClient<WebhookResponse[]>('/webhooks'),
        ]);
        if (!active) return;
        setApiKeys(Array.isArray(keysRes) ? keysRes : []);
        setWebhooks(Array.isArray(hooksRes) ? hooksRes : []);
      } catch (err: unknown) {
        if (!active) return;
        setDevError(err instanceof Error ? err.message : "Developer sozlamalarini yuklab bo'lmadi");
      }
    };
    void loadDeveloper();
    return () => {
      active = false;
    };
  }, [activeTab]);

  const handleStartMfaSetup = async () => {
    setMfaError(null);
    try {
      const res = await apiClient<MfaSetupResponse>('/auth/mfa/setup', { method: 'POST' });
      setMfaSecret(res.secret);
      setMfaQrUri(res.qrCodeUri);
      setMfaRecoveryCodes(res.recoveryCodes || []);
    } catch (err: unknown) {
      setMfaError(err instanceof Error ? err.message : '2FA sozlashni boshlab bo‘lmadi');
    }
  };

  const handleEnableMfa = async (e: React.FormEvent) => {
    e.preventDefault();
    setMfaError(null);
    try {
      await apiClient('/auth/mfa/enable', {
        method: 'POST',
        body: JSON.stringify({ code: mfaVerifyCode }),
      });
      setMfaEnabledSuccess(true);
      setMfaQrUri(null);
      setMfaSecret(null);
    } catch (err: unknown) {
      setMfaError(err instanceof Error ? err.message : '2FA tasdiqlash kodi noto‘g‘ri');
    }
  };

  const handleGenerateTelegramToken = async () => {
    setTelegramError(null);
    try {
      const res = await apiClient<{ pairingToken?: string; token?: string; deepLink?: string }>(
        '/notifications/telegram/token',
        { method: 'POST' }
      );
      const tokenVal = res.pairingToken || res.token;
      if (!tokenVal) {
        throw new Error('Telegram ulanish tokeni qaytarilmadi');
      }
      setTelegramPairToken(tokenVal);
      setTelegramDeepLink(res.deepLink || `https://t.me/kidstoon_bot?start=${tokenVal}`);
    } catch (err: unknown) {
      setTelegramError(err instanceof Error ? err.message : 'Telegram tokenini olishda xatolik');
    }
  };

  const handleCreateApiKey = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newKeyName.trim()) return;
    setDevError(null);
    try {
      const created = await apiClient<ApiKeyCreatedResponse>('/api-keys', {
        method: 'POST',
        body: JSON.stringify({ name: newKeyName.trim(), scopes: 'jobs:read,jobs:write' }),
      });
      setCreatedRawKey(created.rawKey);
      setApiKeys((prev) => [
        {
          id: created.id,
          name: created.name,
          keyPrefix: created.keyPrefix,
          scopes: created.scopes,
          revoked: false,
          createdAt: created.createdAt,
        },
        ...prev,
      ]);
      setNewKeyName('');
    } catch (err: unknown) {
      setDevError(err instanceof Error ? err.message : 'API kalit yaratishda xatolik');
    }
  };

  const handleRevokeApiKey = async (id: string) => {
    setDevError(null);
    try {
      await apiClient(`/api-keys/${id}`, { method: 'DELETE' });
      setApiKeys((prev) => prev.filter((item) => item.id !== id));
    } catch (err: unknown) {
      setDevError(err instanceof Error ? err.message : 'API kalitni bekor qilishda xatolik');
    }
  };

  const handleCreateWebhook = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newWebhookUrl.trim()) return;
    setDevError(null);
    try {
      const created = await apiClient<WebhookResponse>('/webhooks', {
        method: 'POST',
        body: JSON.stringify({
          url: newWebhookUrl.trim(),
          events: 'job.completed,job.failed',
        }),
      });
      setWebhooks((prev) => [created, ...prev]);
      setNewWebhookUrl('');
    } catch (err: unknown) {
      setDevError(err instanceof Error ? err.message : 'Webhook qo‘shishda xatolik');
    }
  };

  const handleDeleteWebhook = async (id: string) => {
    setDevError(null);
    try {
      await apiClient(`/webhooks/${id}`, { method: 'DELETE' });
      setWebhooks((prev) => prev.filter((item) => item.id !== id));
    } catch (err: unknown) {
      setDevError(err instanceof Error ? err.message : 'Webhookni o‘chirishda xatolik');
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div>
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
            Sozlamalar va Integratsiyalar
          </h1>
          <p className="text-xs text-slate-500">
            Profil ma’lumotlari, xavfsizlik (2FA), Telegram bildirishnomalar va API kalitlari
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2 border-b border-slate-200 dark:border-slate-800 pb-3">
          {(
            [
              { id: 'profile', label: 'Profil', icon: User },
              { id: 'security', label: '2FA Xavfsizlik', icon: ShieldCheck },
              { id: 'telegram', label: 'Telegram bildirishnomalar', icon: Send },
              { id: 'developer', label: 'API Kalitlar & Webhooklar', icon: Key },
            ] as const
          ).map((tab) => {
            const Icon = tab.icon;
            return (
              <button
                key={tab.id}
                type="button"
                onClick={() => setActiveTab(tab.id)}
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

        {activeTab === 'profile' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm max-w-xl space-y-4 text-xs">
            <h3 className="text-base font-bold text-slate-900 dark:text-white">Hisob ma’lumotlari</h3>
            <div className="space-y-3">
              <div>
                <div className="font-bold text-slate-500">Ism</div>
                <div className="font-semibold text-slate-900 dark:text-white mt-0.5">
                  {user?.displayName || '—'}
                </div>
              </div>
              <div>
                <div className="font-bold text-slate-500">Elektron pochta</div>
                <div className="font-semibold text-slate-900 dark:text-white mt-0.5">
                  {user?.email || '—'}
                </div>
              </div>
              <div>
                <div className="font-bold text-slate-500">Faol ishchi maydon (Tenant)</div>
                <div className="font-semibold text-slate-900 dark:text-white mt-0.5">
                  {activeTenant?.name || '—'} ({activeTenant?.role || '—'})
                </div>
              </div>
            </div>
          </div>
        )}

        {activeTab === 'security' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm max-w-2xl space-y-6">
            <div className="flex items-center justify-between">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  Ikki bosqichli himoya (2FA TOTP)
                </h3>
                <p className="text-xs text-slate-500 mt-0.5">
                  Authenticator ilovasi orqali hisobingizni himoyalang.
                </p>
              </div>
              {(mfaEnabledSuccess || user?.mfaEnabled) && (
                <span className="px-3 py-1 rounded-full text-xs font-bold bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400">
                  Yoqilgan
                </span>
              )}
            </div>

            {mfaError && (
              <div role="alert" className="p-3 rounded-xl bg-rose-50 dark:bg-rose-950/50 border border-rose-200 dark:border-rose-900 text-rose-700 dark:text-rose-300 text-xs">
                {mfaError}
              </div>
            )}

            {!mfaQrUri && !mfaEnabledSuccess && !user?.mfaEnabled && (
              <button
                type="button"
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
                    2. Zaxira tiklash kodlarini saqlab oling:
                  </div>
                  <div className="grid grid-cols-2 gap-1 text-[11px] font-mono text-slate-600 dark:text-slate-400 bg-white dark:bg-slate-900 p-3 rounded-xl border">
                    {mfaRecoveryCodes.map((rc, idx) => (
                      <div key={idx}>• {rc}</div>
                    ))}
                  </div>
                </div>
                <form onSubmit={handleEnableMfa} className="space-y-3 pt-2">
                  <label className="block text-xs font-bold text-slate-800 dark:text-slate-200">
                    3. 6 xonali tasdiqlash kodi:
                  </label>
                  <div className="flex gap-2">
                    <input
                      type="text"
                      maxLength={6}
                      required
                      value={mfaVerifyCode}
                      onChange={(e) => setMfaVerifyCode(e.target.value)}
                      placeholder="123456"
                      className="px-4 py-2 rounded-xl bg-white dark:bg-slate-900 border text-center font-mono font-bold tracking-widest text-sm"
                    />
                    <button
                      type="submit"
                      className="px-5 py-2 rounded-xl bg-emerald-600 text-white text-xs font-bold hover:bg-emerald-700"
                    >
                      Tasdiqlash &amp; Faollashtirish
                    </button>
                  </div>
                </form>
              </div>
            )}
          </div>
        )}

        {activeTab === 'telegram' && (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm max-w-2xl space-y-6">
            <h3 className="text-base font-bold text-slate-900 dark:text-white">
              Telegram Bildirishnomalari
            </h3>
            {telegramError && (
              <div role="alert" className="p-3 rounded-xl bg-red-50 text-red-700 text-xs">
                {telegramError}
              </div>
            )}
            {!telegramPairToken ? (
              <button
                type="button"
                onClick={handleGenerateTelegramToken}
                className="px-5 py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold hover:bg-indigo-700"
              >
                Ulanish tokenini olish
              </button>
            ) : (
              <div className="space-y-3 text-xs">
                <div className="p-3 rounded-xl bg-slate-50 dark:bg-slate-800 border font-mono flex items-center justify-between">
                  <span>/start {telegramPairToken}</span>
                  <button
                    type="button"
                    onClick={() => {
                      void navigator.clipboard?.writeText(`/start ${telegramPairToken}`);
                      setCopiedPair(true);
                      setTimeout(() => setCopiedPair(false), 2000);
                    }}
                    className="text-indigo-600 font-bold"
                  >
                    {copiedPair ? 'Nusxalandi' : 'Nusxalash'}
                  </button>
                </div>
                {telegramDeepLink && (
                  <a
                    href={telegramDeepLink}
                    target="_blank"
                    rel="noopener noreferrer"
                    className="inline-flex items-center gap-1.5 font-bold text-indigo-600 hover:underline"
                  >
                    <span>Telegram botda ochish</span>
                    <ExternalLink className="w-3.5 h-3.5" />
                  </a>
                )}
              </div>
            )}
          </div>
        )}

        {activeTab === 'developer' && (
          <div className="space-y-6">
            {devError && (
              <div role="alert" className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 text-red-700 text-xs flex items-center gap-2">
                <AlertCircle className="w-4 h-4" />
                <span>{devError}</span>
              </div>
            )}

            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">API Kalitlari</h3>
                <p className="text-xs text-slate-500">Server tomonida generatsiya qilinadigan kalitlar.</p>
              </div>

              {createdRawKey && (
                <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 space-y-2">
                  <div className="text-xs font-bold text-amber-900 dark:text-amber-200">
                    Ushbu maxfiy kalitni saqlab oling! U boshqa ko‘rsatilmaydi:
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
                  placeholder="Kalit nomi"
                  className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
                <button
                  type="submit"
                  className="px-4 py-2 rounded-xl bg-indigo-600 text-white font-bold text-xs hover:bg-indigo-700"
                >
                  + Yaratish
                </button>
              </form>

              <div className="divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800 pt-2">
                {apiKeys.length === 0 ? (
                  <div className="py-4 text-xs text-slate-400">API kalitlari mavjud emas.</div>
                ) : (
                  apiKeys.map((k) => (
                    <div key={k.id} className="py-3 flex items-center justify-between text-xs">
                      <div>
                        <div className="font-bold text-slate-900 dark:text-white">{k.name}</div>
                        <div className="font-mono text-slate-400 text-[11px]">
                          {k.keyPrefix} • {new Date(k.createdAt).toLocaleDateString()}
                        </div>
                      </div>
                      <button
                        type="button"
                        onClick={() => void handleRevokeApiKey(k.id)}
                        className="p-1 text-slate-400 hover:text-red-500"
                        title="Bekor qilish"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </div>

            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-6">
              <div>
                <h3 className="text-base font-bold text-slate-900 dark:text-white">
                  Chiquvchi Webhooklar
                </h3>
              </div>

              <form onSubmit={handleCreateWebhook} className="flex gap-2">
                <input
                  type="url"
                  required
                  value={newWebhookUrl}
                  onChange={(e) => setNewWebhookUrl(e.target.value)}
                  placeholder="https://myserver.uz/api/webhooks/kidstoon"
                  className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                />
                <button
                  type="submit"
                  className="px-4 py-2 rounded-xl bg-indigo-600 text-white font-bold text-xs hover:bg-indigo-700"
                >
                  + Webhook qo‘shish
                </button>
              </form>

              <div className="divide-y divide-slate-100 dark:divide-slate-800 border-t border-slate-100 dark:border-slate-800 pt-2">
                {webhooks.length === 0 ? (
                  <div className="py-4 text-xs text-slate-400">Webhooklar qo‘shilmagan.</div>
                ) : (
                  webhooks.map((w) => (
                    <div key={w.id} className="py-3 flex items-center justify-between text-xs">
                      <div>
                        <div className="font-mono font-bold text-slate-900 dark:text-white">{w.url}</div>
                        <div className="text-slate-400 text-[11px] mt-0.5">Voqealar: {w.events}</div>
                      </div>
                      <button
                        type="button"
                        onClick={() => void handleDeleteWebhook(w.id)}
                        className="p-1 text-slate-400 hover:text-red-500"
                        title="O'chirish"
                      >
                        <Trash2 className="w-4 h-4" />
                      </button>
                    </div>
                  ))
                )}
              </div>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
