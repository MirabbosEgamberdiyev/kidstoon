import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Check,
  Sparkles,
  Zap,
  ShieldCheck,
  HelpCircle,
  ArrowRight,
  Sliders,
  CreditCard,
} from 'lucide-react';
import { Navbar } from '../../components/Navbar';
import { Footer } from '../../components/Footer';
import { useTranslation } from '../../i18n';

export const PricingPage: React.FC = () => {
  const { t, creditUnit } = useTranslation();
  const [currency, setCurrency] = useState<'UZS' | 'USD'>('UZS');
  const [isAnnual, setIsAnnual] = useState<boolean>(false);
  const [videoCount, setVideoCount] = useState<number>(10);

  const plans = [
    {
      id: 'free',
      name: t('plan_free'),
      badge: t('misc_price_free_badge'),
      priceUZS: 0,
      priceUSD: 0,
      credits: t('misc_price_free_credits'),
      videos: t('misc_price_free_videos'),
      features: [
        t('misc_price_free_f1'),
        t('misc_price_free_f2'),
        t('misc_price_free_f3'),
        t('misc_price_free_f4'),
        t('misc_price_free_f5'),
        t('misc_price_free_f6'),
      ],
      cta: t('btn_start_free'),
      highlight: false,
    },
    {
      id: 'creator',
      name: t('plan_creator'),
      badge: t('misc_price_creator_badge'),
      priceUZS: isAnnual ? 119000 : 149000,
      priceUSD: isAnnual ? 12 : 15,
      credits: t('misc_price_creator_credits'),
      videos: t('misc_price_creator_videos'),
      features: [
        t('misc_price_creator_f1'),
        t('misc_price_creator_f2'),
        t('misc_price_creator_f3'),
        t('misc_price_creator_f4'),
        t('misc_price_creator_f5'),
        t('misc_price_creator_f6'),
        t('misc_price_creator_f7'),
        t('misc_price_creator_f8'),
      ],
      cta: t('misc_price_creator_cta'),
      highlight: true,
    },
    {
      id: 'studio',
      name: t('plan_studio'),
      badge: t('misc_price_studio_badge'),
      priceUZS: isAnnual ? 319000 : 399000,
      priceUSD: isAnnual ? 32 : 39,
      credits: t('misc_price_studio_credits'),
      videos: t('misc_price_studio_videos'),
      features: [
        t('misc_price_studio_f1'),
        t('misc_price_studio_f2'),
        t('misc_price_studio_f3'),
        t('misc_price_studio_f4'),
        t('misc_price_studio_f5'),
        t('misc_price_studio_f6'),
        t('misc_price_studio_f7'),
        t('misc_price_studio_f8'),
      ],
      cta: t('misc_price_studio_cta'),
      highlight: false,
    },
    {
      id: 'enterprise',
      name: t('plan_enterprise'),
      badge: t('misc_price_ent_badge'),
      priceUZS: 0,
      priceUSD: 0,
      isCustom: true,
      credits: t('misc_price_ent_credits'),
      videos: t('misc_price_ent_videos'),
      features: [
        t('misc_price_ent_f1'),
        t('misc_price_ent_f2'),
        t('misc_price_ent_f3'),
        t('misc_price_ent_f4'),
        t('misc_price_ent_f5'),
        t('misc_price_ent_f6'),
      ],
      cta: t('misc_price_ent_cta'),
      highlight: false,
    },
  ];

  // Calculate needed credits for calculator
  const creditsNeeded = videoCount * 40;
  const recommendedPlan =
    creditsNeeded <= 30
      ? t('plan_free')
      : creditsNeeded <= 500
      ? t('plan_creator')
      : creditsNeeded <= 1800
      ? t('plan_studio')
      : t('plan_enterprise');

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100 transition-colors">
      <Navbar />

      <main className="flex-1 py-16 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto w-full">
        {/* Header */}
        <div className="text-center max-w-3xl mx-auto space-y-4 mb-12">
          <h1 className="text-3xl sm:text-5xl font-black tracking-tight text-slate-900 dark:text-white">
            {t('pricing_title')}
          </h1>
          <p className="text-base sm:text-lg text-slate-600 dark:text-slate-400">
            {t('pricing_subtitle')}. {t('misc_price_no_card')}
          </p>

          {/* Toggle Switches */}
          <div className="pt-6 flex flex-wrap items-center justify-center gap-6">
            {/* Currency Selector */}
            <div className="inline-flex items-center p-1 rounded-2xl bg-slate-200 dark:bg-slate-800 border border-slate-300 dark:border-slate-700">
              <button
                onClick={() => setCurrency('UZS')}
                className={`px-4 py-1.5 rounded-xl text-xs font-bold transition-all ${
                  currency === 'UZS'
                    ? 'bg-white dark:bg-slate-900 text-indigo-600 dark:text-indigo-400 shadow-sm'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                {t('misc_price_cur_uzs')}
              </button>
              <button
                onClick={() => setCurrency('USD')}
                className={`px-4 py-1.5 rounded-xl text-xs font-bold transition-all ${
                  currency === 'USD'
                    ? 'bg-white dark:bg-slate-900 text-indigo-600 dark:text-indigo-400 shadow-sm'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                USD ($)
              </button>
            </div>

            {/* Billing Interval Selector */}
            <div className="inline-flex items-center p-1 rounded-2xl bg-slate-200 dark:bg-slate-800 border border-slate-300 dark:border-slate-700">
              <button
                onClick={() => setIsAnnual(false)}
                className={`px-4 py-1.5 rounded-xl text-xs font-bold transition-all ${
                  !isAnnual
                    ? 'bg-white dark:bg-slate-900 text-indigo-600 dark:text-indigo-400 shadow-sm'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                {t('misc_price_monthly')}
              </button>
              <button
                onClick={() => setIsAnnual(true)}
                className={`flex items-center gap-1.5 px-4 py-1.5 rounded-xl text-xs font-bold transition-all ${
                  isAnnual
                    ? 'bg-white dark:bg-slate-900 text-indigo-600 dark:text-indigo-400 shadow-sm'
                    : 'text-slate-600 dark:text-slate-400'
                }`}
              >
                <span>{t('misc_price_annual')}</span>
                <span className="px-1.5 py-0.5 rounded-md bg-emerald-100 dark:bg-emerald-900 text-emerald-700 dark:text-emerald-300 text-[10px]">
                  {t('misc_price_discount')}
                </span>
              </button>
            </div>
          </div>
        </div>

        {/* Pricing Cards Grid */}
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-8 items-stretch mb-20">
          {plans.map((plan) => (
            <div
              key={plan.id}
              className={`rounded-3xl p-8 flex flex-col justify-between transition-all relative ${
                plan.highlight
                  ? 'bg-white dark:bg-slate-900 border-2 border-indigo-600 dark:border-indigo-500 shadow-xl shadow-indigo-500/10 scale-105 z-10'
                  : 'bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-md'
              }`}
            >
              {plan.highlight && (
                <div className="absolute -top-3.5 left-1/2 -translate-x-1/2 px-3 py-1 rounded-full bg-gradient-to-r from-indigo-600 to-pink-600 text-white text-xs font-black uppercase tracking-wider shadow-md">
                  {plan.badge}
                </div>
              )}

              <div>
                <div className="flex items-center justify-between mb-4">
                  <h3 className="text-xl font-bold text-slate-900 dark:text-white">
                    {plan.name}
                  </h3>
                  {!plan.highlight && (
                    <span className="text-[11px] font-semibold px-2 py-0.5 rounded-md bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-400">
                      {plan.badge}
                    </span>
                  )}
                </div>

                {/* Price Display */}
                <div className="mb-4">
                  {plan.isCustom ? (
                    <div className="text-3xl font-black text-slate-900 dark:text-white">
                      {t('misc_price_custom')}
                    </div>
                  ) : (
                    <div className="flex items-baseline gap-1">
                      <span className="text-3xl sm:text-4xl font-black text-slate-900 dark:text-white">
                        {currency === 'UZS'
                          ? plan.priceUZS.toLocaleString() + ' ' + t('misc_price_currency_suffix')
                          : '$' + plan.priceUSD}
                      </span>
                      {plan.priceUZS > 0 && (
                        <span className="text-xs text-slate-400 font-semibold">
                          {t('misc_price_per_month')}
                        </span>
                      )}
                    </div>
                  )}
                  <div className="text-xs font-semibold text-indigo-600 dark:text-indigo-400 mt-1">
                    {plan.credits}
                  </div>
                </div>

                <div className="py-3 px-3 rounded-xl bg-slate-50 dark:bg-slate-800/50 text-xs font-medium text-slate-600 dark:text-slate-300 mb-6">
                  {t('misc_price_approx')} <span className="font-bold text-slate-900 dark:text-white">{plan.videos}</span>
                </div>

                {/* Features List */}
                <ul className="space-y-3 text-xs leading-relaxed mb-8">
                  {plan.features.map((feat, idx) => (
                    <li key={idx} className="flex items-start gap-2 text-slate-700 dark:text-slate-300">
                      <Check className="w-4 h-4 text-emerald-500 flex-shrink-0 mt-0.5" />
                      <span>{feat}</span>
                    </li>
                  ))}
                </ul>
              </div>

              {/* Action Button */}
              <Link
                to={plan.isCustom ? '/contact' : '/signup'}
                className={`w-full py-3 rounded-xl text-center text-sm font-bold transition-all ${
                  plan.highlight
                    ? 'bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white shadow-md shadow-pink-500/25 hover:opacity-95'
                    : 'bg-slate-100 dark:bg-slate-800 text-slate-900 dark:text-white hover:bg-slate-200 dark:hover:bg-slate-700'
                }`}
              >
                {plan.cta}
              </Link>
            </div>
          ))}
        </div>

        {/* Interactive Credit Estimator / Calculator */}
        <section className="bg-white dark:bg-slate-900 rounded-3xl p-8 sm:p-12 border border-slate-200 dark:border-slate-800 shadow-sm mb-20">
          <div className="max-w-3xl mx-auto space-y-6">
            <div className="text-center space-y-2">
              <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 text-xs font-bold">
                <Sliders className="w-3.5 h-3.5" />
                <span>{t('misc_price_calc_badge')}</span>
              </div>
              <h2 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
                {t('misc_price_calc_title')}
              </h2>
              <p className="text-sm text-slate-500">
                {t('misc_price_calc_desc')}
              </p>
            </div>

            <div className="space-y-4 pt-4">
              <div className="flex justify-between items-center text-sm font-bold">
                <span>{t('misc_price_calc_count_label')}</span>
                <span className="text-2xl font-black text-indigo-600 dark:text-indigo-400">
                  {videoCount} {t('misc_price_calc_count_value')}
                </span>
              </div>

              <input
                type="range"
                min="1"
                max="60"
                value={videoCount}
                onChange={(e) => setVideoCount(Number(e.target.value))}
                className="w-full h-3 bg-slate-200 dark:bg-slate-800 rounded-lg appearance-none cursor-pointer accent-indigo-600"
              />

              <div className="flex justify-between text-xs text-slate-400 font-semibold">
                <span>{t('misc_price_calc_min')}</span>
                <span>{t('misc_price_calc_mid')}</span>
                <span>{t('misc_price_calc_max')}</span>
              </div>
            </div>

            <div className="p-6 rounded-2xl bg-indigo-50/60 dark:bg-indigo-950/40 border border-indigo-200 dark:border-indigo-800/60 flex flex-col sm:flex-row items-center justify-between gap-4">
              <div>
                <div className="text-xs font-semibold text-slate-500 dark:text-slate-400">
                  {t('misc_price_calc_credits')}{creditsNeeded} {creditUnit(Number(creditsNeeded))}
                </div>
                <div className="text-lg font-bold text-slate-900 dark:text-white">
                  {t('misc_price_calc_recommended')}{' '}
                  <span className="text-indigo-600 dark:text-indigo-400 font-black">
                    {recommendedPlan}
                  </span>
                </div>
              </div>

              <Link
                to="/signup"
                className="flex items-center gap-2 px-6 py-3 rounded-xl bg-indigo-600 text-white font-bold text-sm shadow hover:bg-indigo-700 transition-all"
              >
                <span>{t('misc_price_calc_cta')}</span>
                <ArrowRight className="w-4 h-4" />
              </Link>
            </div>
          </div>
        </section>

        {/* Accepted Payment Methods & Guarantee */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-8 items-center bg-slate-100 dark:bg-slate-900/60 rounded-3xl p-8 border border-slate-200 dark:border-slate-800">
          <div className="space-y-3">
            <div className="flex items-center gap-2 text-indigo-600 dark:text-indigo-400 font-bold text-sm">
              <CreditCard className="w-5 h-5" />
              <span>{t('misc_price_pay_badge')}</span>
            </div>
            <h3 className="text-xl font-bold text-slate-900 dark:text-white">
              {t('misc_price_pay_title')}
            </h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
              {t('misc_price_pay_desc')}
            </p>
          </div>

          <div className="flex flex-col sm:flex-row items-center gap-4 p-6 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800">
            <div className="w-14 h-14 rounded-2xl bg-emerald-100 dark:bg-emerald-950/80 text-emerald-600 dark:text-emerald-400 flex items-center justify-center flex-shrink-0">
              <ShieldCheck className="w-8 h-8" />
            </div>
            <div className="space-y-1 text-center sm:text-left">
              <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                {t('misc_price_guarantee_title')}
              </h4>
              <p className="text-xs text-slate-500 leading-relaxed">
                {t('misc_price_guarantee_desc')}
              </p>
            </div>
          </div>
        </div>
      </main>

      <Footer />
    </div>
  );
};
