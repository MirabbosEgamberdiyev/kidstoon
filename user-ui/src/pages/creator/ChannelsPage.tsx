import React, { useEffect, useState } from 'react';
import {
  Youtube,
  ExternalLink,
  ShieldCheck,
  CheckCircle2,
  Trash2,
  AlertCircle,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { apiClient } from '../../api/client';
import { useTranslation } from '../../i18n';
import { YouTubeAccountResponse, YouTubeChannelResponse } from '../../types/api';

export const ChannelsPage: React.FC = () => {
  const { t } = useTranslation();
  const [channels, setChannels] = useState<YouTubeChannelResponse[]>([]);
  const [accounts, setAccounts] = useState<YouTubeAccountResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [connecting, setConnecting] = useState(false);

  const loadData = async () => {
    setLoading(true);
    setError(null);
    try {
      const [chanRes, accRes] = await Promise.all([
        apiClient<YouTubeChannelResponse[]>('/youtube/channels'),
        apiClient<YouTubeAccountResponse[]>('/youtube/accounts'),
      ]);
      setChannels(Array.isArray(chanRes) ? chanRes : []);
      setAccounts(Array.isArray(accRes) ? accRes : []);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('chan_load_failed'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadData();
  }, []);

  const handleConnectGoogle = async () => {
    setError(null);
    setConnecting(true);
    try {
      const res = await apiClient<{ authorizationUrl: string; state: string; codeVerifier: string }>(
        '/youtube/oauth/initiate'
      );
      if (res.codeVerifier) {
        sessionStorage.setItem('kidstoon_yt_verifier', res.codeVerifier);
        sessionStorage.setItem('kidstoon_yt_state', res.state);
      }
      window.location.href = res.authorizationUrl;
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('chan_oauth_failed'));
      setConnecting(false);
    }
  };

  const handleDisconnectAccount = async (accountId: string) => {
    if (!window.confirm(t('chan_confirm_disconnect'))) return;
    setError(null);
    try {
      await apiClient(`/youtube/accounts/${accountId}`, { method: 'DELETE' });
      await loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('chan_disconnect_failed'));
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              {t('chan_title')}
            </h1>
            <p className="text-xs text-slate-500">
              {t('chan_subtitle')}
            </p>
          </div>

          <button
            type="button"
            onClick={() => void handleConnectGoogle()}
            disabled={connecting}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-red-600 hover:bg-red-700 text-white font-bold text-xs shadow transition-colors disabled:opacity-50"
          >
            <Youtube className="w-4 h-4" />
            <span>{connecting ? t('chan_connecting') : t('chan_connect')}</span>
          </button>
        </div>

        {error && (
          <div role="alert" className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 text-red-700 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <div className="py-12 text-center text-xs text-slate-400">{t('chan_loading')}</div>
        ) : channels.length === 0 ? (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-10 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
            {t('chan_empty')}
          </div>
        ) : (
          <div className="space-y-4">
            {channels.map((channel) => {
              const linkedAccount = accounts.find((a) => a.id === channel.accountId);
              return (
                <div
                  key={channel.id}
                  className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col md:flex-row md:items-center justify-between gap-6"
                >
                  <div className="flex items-center gap-4">
                    <div className="w-14 h-14 rounded-2xl bg-gradient-to-tr from-red-500 to-amber-500 flex items-center justify-center text-white shadow-md flex-shrink-0">
                      <Youtube className="w-7 h-7" />
                    </div>
                    <div>
                      <div className="flex items-center gap-2">
                        <h3 className="font-bold text-base text-slate-900 dark:text-white">
                          {channel.title}
                        </h3>
                        <span className="px-2 py-0.5 rounded-md bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400 text-[10px] font-bold flex items-center gap-1">
                          <CheckCircle2 className="w-3 h-3" /> {channel.active ? t('chan_active') : t('chan_inactive')}
                        </span>
                      </div>
                      <div className="text-xs text-slate-400 mt-1">
                        {channel.handle ? `${channel.handle} • ` : ''}
                        {t('chan_lang')} {channel.defaultLanguage?.toUpperCase()} • {t('chan_privacy')} {channel.defaultPrivacy}
                        {linkedAccount ? ` • ${linkedAccount.email} (${linkedAccount.tokenStatus})` : ''}
                      </div>
                    </div>
                  </div>

                  <div className="flex items-center gap-3 text-xs">
                    <span className="text-slate-500 font-semibold">
                      COPPA: {channel.madeForKidsDefault ? t('chan_made_for_kids') : t('chan_regular')}
                    </span>
                    <button
                      type="button"
                      onClick={() => void handleDisconnectAccount(channel.accountId)}
                      className="p-2.5 rounded-xl text-red-500 hover:bg-red-50 dark:hover:bg-red-950/30"
                      title={t('chan_disconnect_title')}
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  </div>
                </div>
              );
            })}
          </div>
        )}

        <div className="p-6 rounded-3xl bg-slate-100 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-3 text-xs leading-relaxed text-slate-600 dark:text-slate-400">
          <div className="flex items-center gap-2 font-bold text-slate-900 dark:text-white text-sm">
            <ShieldCheck className="w-4 h-4 text-emerald-500" />
            <span>{t('chan_security_title')}</span>
          </div>
          <p>
            {t('chan_security_p1')}{' '}
            <a
              href="https://myaccount.google.com/permissions"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-600 dark:text-indigo-400 font-bold hover:underline inline-flex items-center gap-1"
            >
              {t('chan_google_settings')} <ExternalLink className="w-3 h-3" />
            </a>
            {t('chan_security_p2')}
          </p>
        </div>
      </div>
    </AppLayout>
  );
};
