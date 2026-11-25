import React, { useState } from 'react';
import {
  CreditCard,
  PlusCircle,
  CheckCircle2,
  Download,
  ShieldCheck,
  TrendingUp,
  Receipt,
  ArrowRight,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';

export const BillingPage: React.FC = () => {
  const { activeTenant } = useAuth();
  const [topUpModalOpen, setTopUpModalOpen] = useState(false);
  const [selectedPack, setSelectedPack] = useState<number>(300);
  const [selectedProvider, setSelectedProvider] = useState<'payme' | 'click' | 'uzum' | 'stripe'>('payme');
  const [loading, setLoading] = useState(false);

  const creditPacks = [
    { credits: 100, priceUZS: "35,000 so'm", priceUSD: "$3.5", popular: false },
    { credits: 300, priceUZS: "89,000 so'm", priceUSD: "$8.9", popular: true },
    { credits: 1000, priceUZS: "249,000 so'm", priceUSD: "$24.9", popular: false },
  ];

  const transactions = [
    {
      id: "tx-1",
      description: "Oylik obuna to'lovi (Creator Plan)",
      amount: "149,000 UZS",
      credits: "+500 kredit",
      date: "2026-03-01",
      status: "COMPLETED",
    },
    {
      id: "tx-2",
      description: "Multfilm generatsiyasi: 'Sehrli Ayiqcha'",
      amount: "-",
      credits: "-30 kredit",
      date: "2026-03-01",
      status: "COMPLETED",
    },
    {
      id: "tx-3",
      description: "Qo'shimcha kredit paketi (Top-up)",
      amount: "89,000 UZS",
      credits: "+300 kredit",
      date: "2026-02-20",
      status: "COMPLETED",
    },
  ];

  const handleCheckout = () => {
    setLoading(true);
    setTimeout(() => {
      setLoading(false);
      setTopUpModalOpen(false);
      alert(`${selectedPack} kredit balansingizga muvaffaqiyatli qo'shildi! To'lov tizimi: ${selectedProvider.toUpperCase()}`);
    }, 1000);
  };

  return (
    <AppLayout>
      <div className="space-y-8 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              Billing va Kreditlar
            </h1>
            <p className="text-xs text-slate-500">
              Obunangiz, kreditlar balansi va xaridlar tarixi
            </p>
          </div>

          <button
            onClick={() => setTopUpModalOpen(true)}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-gradient-to-r from-indigo-600 to-pink-600 text-white font-bold text-xs shadow-md hover:opacity-95"
          >
            <PlusCircle className="w-4 h-4" />
            <span>Kredit sotib olish</span>
          </button>
        </div>

        {/* Current Plan & Balance Overview */}
        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          {/* Plan Card */}
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-slate-400">
                Joriy Obuna
              </span>
              <span className="px-2.5 py-0.5 rounded-full text-xs font-bold bg-indigo-100 dark:bg-indigo-950 text-indigo-700 dark:text-indigo-400">
                Faol
              </span>
            </div>

            <div className="flex items-baseline gap-2">
              <h3 className="text-2xl font-black text-slate-900 dark:text-white capitalize">
                {activeTenant?.planId || 'Creator'} Plan
              </h3>
              <span className="text-xs text-slate-500 font-semibold">
                149,000 UZS / oy
              </span>
            </div>

            <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
              Oylik 500 kredit, 1080p Full HD render, to'liq tijoriy litsenziya va YouTube ga to'g'ridan-to'g'ri yuklash.
            </p>

            <div className="pt-2 flex items-center gap-3">
              <button
                onClick={() => alert("Studio tarifiga o'tish")}
                className="px-4 py-2 rounded-xl bg-indigo-600 text-white text-xs font-bold hover:bg-indigo-700"
              >
                Tarifni oshirish (Upgrade)
              </button>
              <button
                onClick={() => alert("Obunani bekor qilish")}
                className="px-3 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 text-xs font-semibold hover:bg-slate-50"
              >
                Bekor qilish
              </button>
            </div>
          </div>

          {/* Credits Balance Card */}
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
            <div className="flex items-center justify-between">
              <span className="text-xs font-bold uppercase tracking-wider text-slate-400">
                Mavjud Kredit Balansi
              </span>
              <span className="text-xs font-semibold text-emerald-500 flex items-center gap-1">
                <CheckCircle2 className="w-3.5 h-3.5" /> Yetarli
              </span>
            </div>

            <div className="text-3xl sm:text-4xl font-black text-indigo-600 dark:text-indigo-400">
              300 kredit
            </div>

            <p className="text-xs text-slate-500">
              Taxminan 7-10 ta yangi to'liq multfilm yaratish uchun yetarli. Kreditlar muddati tugamaydi.
            </p>

            <div className="pt-2">
              <button
                onClick={() => setTopUpModalOpen(true)}
                className="w-full py-2.5 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-slate-200 dark:hover:bg-slate-700 text-slate-900 dark:text-white text-xs font-bold transition-colors"
              >
                + Balansni to'ldirish
              </button>
            </div>
          </div>
        </div>

        {/* Transaction History Table */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
          <div className="p-6 border-b border-slate-100 dark:border-slate-800 flex items-center justify-between">
            <h3 className="font-extrabold text-base text-slate-900 dark:text-white flex items-center gap-2">
              <Receipt className="w-4 h-4 text-indigo-500" />
              <span>Tranzaksiyalar va kreditlar jurnali (Ledger)</span>
            </h3>
            <button
              onClick={() => alert("Kvitansiyalar yuklab olindi")}
              className="text-xs font-bold text-indigo-600 dark:text-indigo-400 hover:underline flex items-center gap-1"
            >
              <Download className="w-3.5 h-3.5" />
              <span>Invoyslarni yuklash</span>
            </button>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {transactions.map((tx) => (
              <div
                key={tx.id}
                className="p-4 sm:p-5 flex items-center justify-between gap-4 text-xs"
              >
                <div>
                  <div className="font-bold text-slate-900 dark:text-white">
                    {tx.description}
                  </div>
                  <div className="text-slate-400 mt-0.5">{tx.date}</div>
                </div>

                <div className="text-right">
                  <div
                    className={`font-black ${
                      tx.credits.startsWith('+') ? 'text-emerald-500' : 'text-slate-600 dark:text-slate-400'
                    }`}
                  >
                    {tx.credits}
                  </div>
                  {tx.amount !== '-' && (
                    <div className="text-slate-500 font-semibold mt-0.5">{tx.amount}</div>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Top-Up Modal */}
        {topUpModalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 max-w-lg w-full border border-slate-200 dark:border-slate-800 shadow-2xl space-y-6">
              <div className="flex items-center justify-between">
                <h3 className="text-lg font-bold text-slate-900 dark:text-white">
                  Kredit paketini tanlang
                </h3>
                <button
                  onClick={() => setTopUpModalOpen(false)}
                  className="text-slate-400 hover:text-slate-600"
                >
                  ✕
                </button>
              </div>

              {/* Packs Grid */}
              <div className="grid grid-cols-3 gap-3">
                {creditPacks.map((p) => (
                  <div
                    key={p.credits}
                    onClick={() => setSelectedPack(p.credits)}
                    className={`p-4 rounded-2xl border text-center cursor-pointer transition-all ${
                      selectedPack === p.credits
                        ? 'border-indigo-600 bg-indigo-50/50 dark:bg-indigo-950/40 shadow-sm'
                        : 'border-slate-200 dark:border-slate-800 hover:bg-slate-50'
                    }`}
                  >
                    <div className="text-lg font-black text-indigo-600 dark:text-indigo-400">
                      {p.credits}
                    </div>
                    <div className="text-[10px] text-slate-400 uppercase font-bold mt-0.5">
                      kredit
                    </div>
                    <div className="text-xs font-bold text-slate-900 dark:text-white mt-2">
                      {p.priceUZS}
                    </div>
                  </div>
                ))}
              </div>

              {/* Payment Methods */}
              <div className="space-y-2">
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300">
                  To'lov usulini tanlang:
                </label>
                <div className="grid grid-cols-2 sm:grid-cols-4 gap-2">
                  {[
                    { id: 'payme', label: 'Payme' },
                    { id: 'click', label: 'Click' },
                    { id: 'uzum', label: 'Uzum Bank' },
                    { id: 'stripe', label: 'Stripe / Karta' },
                  ].map((m) => (
                    <button
                      key={m.id}
                      type="button"
                      onClick={() => setSelectedProvider(m.id as any)}
                      className={`p-2.5 rounded-xl border text-xs font-bold transition-all ${
                        selectedProvider === m.id
                          ? 'border-indigo-600 bg-indigo-50 dark:bg-indigo-950/40 text-indigo-600 dark:text-indigo-400'
                          : 'border-slate-200 dark:border-slate-800 text-slate-600'
                      }`}
                    >
                      {m.label}
                    </button>
                  ))}
                </div>
              </div>

              <button
                onClick={handleCheckout}
                disabled={loading}
                className="w-full py-3 rounded-2xl bg-indigo-600 text-white font-bold text-sm shadow hover:bg-indigo-700 transition-colors disabled:opacity-50"
              >
                {loading ? 'To‘lov amalga oshirilmoqda...' : 'To‘lovga o‘tish'}
              </button>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
