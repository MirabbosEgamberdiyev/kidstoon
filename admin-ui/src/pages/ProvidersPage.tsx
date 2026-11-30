import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { ProvidersHealthResponse } from '../types';
import { useTranslation } from '../i18n';
import { Cpu, ShieldCheck, AlertTriangle, RefreshCw, Zap, DollarSign } from 'lucide-react';

export const ProvidersPage: React.FC = () => {
  const { t, formatCurrency } = useTranslation();
  const [data, setData] = useState<ProvidersHealthResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [togglingProvider, setTogglingProvider] = useState<string | null>(null);

  const loadData = async () => {
    try {
      setIsLoading(true);
      const res = await staffApi.getProvidersHealth();
      setData(res);
    } catch (err) {
      console.error('Failed to load provider health', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleToggleFailover = async (providerKey: string) => {
    setTogglingProvider(providerKey);
    try {
      await staffApi.toggleProviderFailover(providerKey);
      await loadData();
    } catch (err) {
      console.error('Failed to toggle failover', err);
    } finally {
      setTogglingProvider(null);
    }
  };

  if (isLoading || !data) {
    return (
      <div className="flex items-center justify-center py-24 text-slate-500">
        <div className="w-8 h-8 border-2 border-indigo-500 border-t-transparent rounded-full animate-spin"></div>
      </div>
    );
  }

  const providersList = [
    { key: 'llm', name: t('providers.group.llm'), info: data.llm },
    { key: 'image', name: t('providers.group.image'), info: data.image },
    { key: 'music', name: t('providers.group.music'), info: data.music },
    { key: 'video', name: t('providers.group.video'), info: data.video },
  ];

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('providers.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('providers.subtitle')}
          </p>
        </div>

        <button
          onClick={loadData}
          className="flex items-center space-x-2 px-3.5 py-2 bg-slate-900 hover:bg-slate-800 text-slate-300 border border-slate-800 rounded-lg text-xs font-semibold transition"
        >
          <RefreshCw className="w-3.5 h-3.5" />
          <span>{t('providers.refreshStatus')}</span>
        </button>
      </div>

      {/* Budget Guardrail Card */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center justify-between border-b border-slate-800 pb-4">
          <div className="flex items-center space-x-2">
            <DollarSign className="w-5 h-5 text-emerald-400" />
            <h2 className="text-base font-semibold text-white">{t('providers.budget.title')}</h2>
          </div>
          <span className="text-xs px-2.5 py-0.5 rounded-full font-bold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
            {t('providers.budget.protectionActive')}
          </span>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6 mt-6">
          <div className="p-4 bg-slate-950/60 border border-slate-800 rounded-xl">
            <span className="text-xs text-slate-400">{t('providers.budget.spentToday')}</span>
            <div className="text-2xl font-bold text-white mt-1">
              {formatCurrency(data.budgetGuard.spentTodayUsd, 'USD')}
            </div>
          </div>

          <div className="p-4 bg-slate-950/60 border border-slate-800 rounded-xl">
            <span className="text-xs text-slate-400">{t('providers.budget.dailyCeiling')}</span>
            <div className="text-2xl font-bold text-indigo-400 mt-1">
              {formatCurrency(data.budgetGuard.dailyLimitUsd, 'USD')}
            </div>
          </div>

          <div className="p-4 bg-slate-950/60 border border-slate-800 rounded-xl">
            <span className="text-xs text-slate-400">{t('providers.budget.remaining')}</span>
            <div className="text-2xl font-bold text-emerald-400 mt-1">
              {formatCurrency(data.budgetGuard.dailyLimitUsd - data.budgetGuard.spentTodayUsd, 'USD')}
            </div>
          </div>
        </div>
      </div>

      {/* Providers Grid */}
      <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
        {providersList.map(({ key, name, info }) => (
          <div key={key} className="bg-slate-900 border border-slate-800 rounded-xl p-6 space-y-5">
            <div className="flex items-center justify-between">
              <div>
                <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{name}</span>
                <h3 className="text-lg font-bold text-white mt-0.5">{info.provider}</h3>
              </div>
              <span
                className={`px-2.5 py-1 rounded text-xs font-bold uppercase ${
                  info.status === 'HEALTHY'
                    ? 'bg-emerald-500/10 text-emerald-400 border border-emerald-500/20'
                    : 'bg-rose-500/10 text-rose-400 border border-rose-500/20'
                }`}
              >
                {info.status === 'HEALTHY' ? t('providers.status.healthy') : info.status}
              </span>
            </div>

            <div className="p-4 bg-slate-950/70 border border-slate-800/80 rounded-xl space-y-2.5 text-xs">
              <div className="flex justify-between">
                <span className="text-slate-400">{t('providers.circuitBreaker')}</span>
                <span className="font-mono font-bold text-emerald-400">{info.circuitBreaker}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">{t('providers.costToday')}</span>
                <span className="font-semibold text-slate-200">{formatCurrency(info.costTodayUsd, 'USD')}</span>
              </div>
              <div className="flex justify-between">
                <span className="text-slate-400">{t('providers.failoverReady')}</span>
                <span className="text-indigo-400 font-semibold">{t('providers.failoverEnabled')}</span>
              </div>
            </div>

            <div className="flex justify-end pt-2">
              <button
                onClick={() => handleToggleFailover(key)}
                disabled={togglingProvider === key}
                className="flex items-center space-x-1.5 px-3 py-1.5 bg-slate-800 hover:bg-slate-750 text-indigo-400 border border-slate-700 rounded-lg text-xs font-semibold transition"
              >
                <Zap className="w-3.5 h-3.5" />
                <span>{togglingProvider === key ? t('providers.switching') : t('providers.simulateFailover')}</span>
              </button>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
};
