import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { Tenant, ModerationItem } from '../types';
import { useTranslation } from '../i18n';
import type { TranslationKey } from '../i18n/translations';
import { ShieldAlert, CheckCircle2, XCircle, AlertTriangle, MessageSquare, Check, Ban } from 'lucide-react';

const STATUS_KEYS: Record<string, TranslationKey> = {
  PENDING: 'moderation.status.PENDING',
  APPROVED: 'moderation.status.APPROVED',
  BLOCKED: 'moderation.status.BLOCKED',
};

export const ModerationQueuePage: React.FC = () => {
  const { t } = useTranslation();
  const statusLabel = (s: string) => (STATUS_KEYS[s] ? t(STATUS_KEYS[s]) : s);
  const [flaggedTenants, setFlaggedTenants] = useState<Tenant[]>([]);
  const [moderationItems, setModerationItems] = useState<ModerationItem[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  const [resolvingItemId, setResolvingItemId] = useState<string | null>(null);

  const loadData = async () => {
    try {
      setIsLoading(true);
      const [tenants, items] = await Promise.all([
        staffApi.listFlaggedTenants(),
        staffApi.getModerationQueue(),
      ]);
      setFlaggedTenants(tenants || []);
      setModerationItems(items || []);
    } catch (err) {
      console.error('Failed to load moderation data', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleResolveTenant = async (tenantId: string) => {
    try {
      await staffApi.resolveFlaggedTenant(tenantId);
      await loadData();
    } catch (err) {
      console.error('Failed to resolve flagged tenant', err);
    }
  };

  const handleResolveItem = async (id: string, action: 'APPROVE' | 'BLOCK') => {
    setResolvingItemId(id);
    try {
      await staffApi.resolveModerationItem(id, action, `Manually resolved as ${action} by moderator`);
      await loadData();
    } catch (err) {
      console.error('Failed to resolve moderation item', err);
    } finally {
      setResolvingItemId(null);
    }
  };

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-bold text-white tracking-tight">{t('moderation.title')}</h1>
        <p className="text-sm text-slate-400 mt-1">
          {t('moderation.subtitle')}
        </p>
      </div>

      {/* Flagged Tenants Alert Box */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center justify-between border-b border-slate-800 pb-4">
          <div className="flex items-center space-x-2">
            <AlertTriangle className="w-5 h-5 text-amber-400" />
            <h2 className="text-base font-semibold text-white">
              {t('moderation.flagged.title', { count: flaggedTenants.length })}
            </h2>
          </div>
          <span className="text-xs text-slate-400">{t('moderation.flagged.hint')}</span>
        </div>

        <div className="mt-4">
          {isLoading ? (
            <div className="py-6 text-center text-slate-500 text-sm">{t('moderation.flagged.loading')}</div>
          ) : flaggedTenants.length === 0 ? (
            <div className="py-6 text-center text-sm text-emerald-400 flex items-center justify-center space-x-2">
              <CheckCircle2 className="w-4 h-4" />
              <span>{t('moderation.flagged.empty')}</span>
            </div>
          ) : (
            <div className="divide-y divide-slate-800/60">
              {flaggedTenants.map((tn) => (
                <div key={tn.id} className="py-4 flex items-center justify-between">
                  <div>
                    <div className="font-semibold text-white">{tn.name}</div>
                    <div className="text-xs text-amber-400 font-mono mt-0.5">
                      {t('moderation.flagged.strikes', { count: tn.violationStrikes || 3 })}
                    </div>
                  </div>
                  <button
                    onClick={() => handleResolveTenant(tn.id)}
                    className="px-3 py-1.5 bg-emerald-500/10 hover:bg-emerald-500/20 text-emerald-400 border border-emerald-500/20 rounded-lg text-xs font-semibold transition"
                  >
                    {t('moderation.flagged.resolve')}
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>

      {/* Content Queue */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center justify-between border-b border-slate-800 pb-4">
          <div className="flex items-center space-x-2">
            <ShieldAlert className="w-5 h-5 text-indigo-400" />
            <h2 className="text-base font-semibold text-white">{t('moderation.queue.title')}</h2>
          </div>
          <span className="text-xs text-slate-400">{t('moderation.queue.count', { count: moderationItems.length })}</span>
        </div>

        <div className="mt-4">
          {isLoading ? (
            <div className="py-6 text-center text-slate-500 text-sm">{t('moderation.queue.loading')}</div>
          ) : moderationItems.length === 0 ? (
            <div className="py-8 text-center text-slate-500 text-sm">{t('moderation.queue.empty')}</div>
          ) : (
            <div className="space-y-4">
              {moderationItems.map((item) => (
                <div
                  key={item.id}
                  className="p-4 bg-slate-950/70 border border-slate-800 rounded-xl flex flex-col md:flex-row md:items-center justify-between gap-4"
                >
                  <div className="space-y-1.5 flex-1">
                    <div className="flex items-center space-x-2">
                      <span className="px-2 py-0.5 rounded text-[10px] font-bold uppercase bg-slate-800 text-indigo-300 border border-slate-700">
                        {item.type}
                      </span>
                      <span
                        className={`px-2 py-0.5 rounded text-[10px] font-bold uppercase ${
                          item.status === 'PENDING'
                            ? 'bg-amber-500/10 text-amber-400 border border-amber-500/20'
                            : item.status === 'APPROVED'
                            ? 'bg-emerald-500/10 text-emerald-400 border border-emerald-500/20'
                            : 'bg-rose-500/10 text-rose-400 border border-rose-500/20'
                        }`}
                      >
                        {statusLabel(item.status)}
                      </span>
                      <span className="text-xs text-slate-500 font-mono">{t('moderation.item.id', { id: item.id })}</span>
                    </div>

                    <div className="text-sm font-medium text-slate-200">
                      "{item.content}"
                    </div>

                    <div className="text-xs text-rose-400">
                      {t('moderation.item.reason')} <strong>{item.reason}</strong>
                    </div>
                  </div>

                  <div className="flex items-center space-x-2 shrink-0">
                    {item.status === 'PENDING' ? (
                      <>
                        <button
                          onClick={() => handleResolveItem(item.id, 'APPROVE')}
                          disabled={resolvingItemId === item.id}
                          className="flex items-center space-x-1 px-3 py-1.5 bg-emerald-600 hover:bg-emerald-500 text-white rounded-lg text-xs font-semibold transition"
                        >
                          <Check className="w-3.5 h-3.5" />
                          <span>{t('moderation.item.approve')}</span>
                        </button>
                        <button
                          onClick={() => handleResolveItem(item.id, 'BLOCK')}
                          disabled={resolvingItemId === item.id}
                          className="flex items-center space-x-1 px-3 py-1.5 bg-rose-600 hover:bg-rose-500 text-white rounded-lg text-xs font-semibold transition"
                        >
                          <Ban className="w-3.5 h-3.5" />
                          <span>{t('moderation.item.block')}</span>
                        </button>
                      </>
                    ) : (
                      <span className="text-xs text-slate-500">
                        {item.resolutionNotes || t('moderation.item.processed')}
                      </span>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
