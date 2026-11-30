import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { SubscriptionPlan, PromoCode } from '../types';
import { useTranslation } from '../i18n';
import { Tag, Plus, CheckCircle2, XCircle, Layers, X, Sparkles } from 'lucide-react';

export const PlansPromoPage: React.FC = () => {
  const { t, formatDate, formatNumber, formatCurrency } = useTranslation();
  const [plans, setPlans] = useState<SubscriptionPlan[]>([]);
  const [promoCodes, setPromoCodes] = useState<PromoCode[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  // New promo modal state
  const [showPromoModal, setShowPromoModal] = useState(false);
  const [code, setCode] = useState('');
  const [discountPercent, setDiscountPercent] = useState(20);
  const [bonusCredits, setBonusCredits] = useState(50);
  const [maxUses, setMaxUses] = useState(200);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const loadData = async () => {
    try {
      setIsLoading(true);
      const [pl, pr] = await Promise.all([staffApi.listPlans(), staffApi.listPromoCodes()]);
      setPlans(pl || []);
      setPromoCodes(pr || []);
    } catch (err) {
      console.error('Failed to load plans & promos', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, []);

  const handleCreatePromo = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!code) return;
    setIsSubmitting(true);
    try {
      await staffApi.createPromoCode({
        code: code.toUpperCase(),
        discountPercent,
        bonusCredits,
        maxUses,
        expiresAt: new Date(Date.now() + 30 * 24 * 60 * 60 * 1000).toISOString(),
      });
      setShowPromoModal(false);
      setCode('');
      await loadData();
    } catch (err) {
      console.error('Failed to create promo code', err);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div className="space-y-8">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('plans.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('plans.subtitle')}
          </p>
        </div>

        <button
          onClick={() => setShowPromoModal(true)}
          className="flex items-center space-x-2 px-4 py-2 bg-indigo-600 hover:bg-indigo-500 text-white rounded-lg text-xs font-semibold transition"
        >
          <Plus className="w-4 h-4" />
          <span>{t('plans.createPromo')}</span>
        </button>
      </div>

      {/* Subscription Plans Grid */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center space-x-2 border-b border-slate-800 pb-4 mb-6">
          <Layers className="w-5 h-5 text-indigo-400" />
          <h2 className="text-base font-semibold text-white">{t('plans.tiers.title')}</h2>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
          {plans.map((plan) => (
            <div
              key={plan.id}
              className="p-5 rounded-xl bg-slate-950/70 border border-slate-800 flex flex-col justify-between space-y-4"
            >
              <div>
                <span className="text-xs uppercase font-bold text-indigo-400">{plan.name}</span>
                <div className="text-xl font-bold text-white mt-1">
                  {plan.priceUzs > 0 ? t('plans.priceUzs', { amount: formatNumber(plan.priceUzs) }) : t('plans.free')}
                </div>
                <div className="text-xs text-slate-400">
                  {plan.priceUsd > 0
                    ? t('plans.priceUsd', { amount: formatCurrency(plan.priceUsd, 'USD') })
                    : t('plans.noCard')}
                </div>
              </div>

              <div className="space-y-2 text-xs border-t border-slate-800 pt-3">
                <div className="flex justify-between text-slate-300">
                  <span>{t('plans.monthlyCredits')}</span>
                  <span className="font-bold text-amber-400">{plan.monthlyCredits}</span>
                </div>
                <div className="flex justify-between text-slate-300">
                  <span>{t('plans.maxChannels')}</span>
                  <span className="font-semibold text-white">{plan.maxChannels}</span>
                </div>
                <div className="flex justify-between text-slate-300">
                  <span>{t('plans.dailyUploads')}</span>
                  <span className="font-semibold text-white">{t('plans.perDay', { count: plan.maxDailyUploads })}</span>
                </div>
                <div className="flex justify-between text-slate-300">
                  <span>{t('plans.watermark')}</span>
                  <span className={plan.watermark ? 'text-amber-400 font-semibold' : 'text-slate-500'}>
                    {plan.watermark ? t('plans.watermark.yes') : t('plans.watermark.no')}
                  </span>
                </div>
              </div>

              <div className="text-[11px] text-slate-400 space-y-1">
                {plan.features?.map((f, i) => (
                  <div key={i} className="flex items-center space-x-1.5">
                    <span className="text-indigo-400">&bull;</span>
                    <span>{f}</span>
                  </div>
                ))}
              </div>
            </div>
          ))}
        </div>
      </div>

      {/* Promo Codes Table */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
        <div className="p-5 border-b border-slate-800 flex items-center justify-between">
          <div className="flex items-center space-x-2">
            <Tag className="w-5 h-5 text-amber-400" />
            <h2 className="text-base font-semibold text-white">{t('plans.promos.title')}</h2>
          </div>
          <span className="text-xs text-slate-400">{t('plans.promos.count', { count: promoCodes.length })}</span>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-300">
            <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
              <tr>
                <th className="px-6 py-3.5">{t('plans.col.code')}</th>
                <th className="px-6 py-3.5">{t('plans.col.discount')}</th>
                <th className="px-6 py-3.5">{t('plans.col.bonus')}</th>
                <th className="px-6 py-3.5">{t('plans.col.uses')}</th>
                <th className="px-6 py-3.5">{t('plans.col.status')}</th>
                <th className="px-6 py-3.5">{t('plans.col.expires')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {isLoading ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {t('plans.promos.loading')}
                  </td>
                </tr>
              ) : promoCodes.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {t('plans.promos.empty')}
                  </td>
                </tr>
              ) : (
                promoCodes.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-850/40 transition">
                    <td className="px-6 py-4 font-mono font-bold text-white text-base tracking-wider">
                      {p.code}
                    </td>
                    <td className="px-6 py-4 font-semibold text-emerald-400">
                      {t('plans.promo.off', { percent: p.discountPercent })}
                    </td>
                    <td className="px-6 py-4 font-bold text-amber-400">
                      {t('plans.promo.bonus', { count: p.bonusCredits })}
                    </td>
                    <td className="px-6 py-4 text-xs font-medium text-slate-300">
                      {t('plans.promo.used', { used: p.usedCount, max: p.maxUses })}
                    </td>
                    <td className="px-6 py-4">
                      {p.active ? (
                        <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                          <CheckCircle2 className="w-3 h-3" />
                          <span>{t('plans.promo.active')}</span>
                        </span>
                      ) : (
                        <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-slate-500/10 text-slate-400 border border-slate-500/20">
                          <XCircle className="w-3 h-3" />
                          <span>{t('plans.promo.expired')}</span>
                        </span>
                      )}
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-400 font-mono">
                      {formatDate(p.expiresAt, '')}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Create Promo Modal */}
      {showPromoModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setShowPromoModal(false)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleCreatePromo} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('plans.modal.title')}</h3>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('plans.modal.code')}
                </label>
                <input
                  type="text"
                  required
                  placeholder={t('plans.modal.codePlaceholder')}
                  value={code}
                  onChange={(e) => setCode(e.target.value.toUpperCase())}
                  className="w-full uppercase font-mono tracking-wider bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div className="grid grid-cols-2 gap-4">
                <div>
                  <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                    {t('plans.modal.discount')}
                  </label>
                  <input
                    type="number"
                    min={0}
                    max={100}
                    required
                    value={discountPercent}
                    onChange={(e) => setDiscountPercent(parseInt(e.target.value) || 0)}
                    className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                  />
                </div>
                <div>
                  <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                    {t('plans.modal.bonus')}
                  </label>
                  <input
                    type="number"
                    min={0}
                    required
                    value={bonusCredits}
                    onChange={(e) => setBonusCredits(parseInt(e.target.value) || 0)}
                    className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('plans.modal.maxUses')}
                </label>
                <input
                  type="number"
                  min={1}
                  required
                  value={maxUses}
                  onChange={(e) => setMaxUses(parseInt(e.target.value) || 1)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setShowPromoModal(false)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="submit"
                  disabled={isSubmitting || !code}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isSubmitting ? t('plans.modal.creating') : t('plans.modal.issue')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
