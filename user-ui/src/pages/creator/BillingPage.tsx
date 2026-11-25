import React, { useEffect, useState } from 'react';
import {
  PlusCircle,
  CheckCircle2,
  Receipt,
  AlertCircle,
  Ticket,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';
import { apiClient } from '../../api/client';
import {
  CheckoutResponse,
  CreditBalanceResponse,
  CreditLedgerResponse,
  PageResponse,
  PlanResponse,
  RedeemPromoResponse,
} from '../../types/api';

type PaymentProvider = 'PAYME' | 'CLICK' | 'STRIPE';

export const BillingPage: React.FC = () => {
  const { activeTenant } = useAuth();
  const [balance, setBalance] = useState<CreditBalanceResponse | null>(null);
  const [ledger, setLedger] = useState<CreditLedgerResponse[]>([]);
  const [plans, setPlans] = useState<PlanResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [topUpModalOpen, setTopUpModalOpen] = useState(false);
  const [selectedPack, setSelectedPack] = useState<number>(300);
  const [selectedProvider, setSelectedProvider] = useState<PaymentProvider>('PAYME');
  const [submittingCheckout, setSubmittingCheckout] = useState(false);

  const [promoCode, setPromoCode] = useState('');
  const [promoMessage, setPromoMessage] = useState<string | null>(null);

  const creditPacks = [
    { credits: 100, priceUZS: "50,000 so'm" },
    { credits: 300, priceUZS: "150,000 so'm" },
    { credits: 1000, priceUZS: "500,000 so'm" },
  ];

  const loadBilling = async () => {
    setLoading(true);
    setError(null);
    try {
      const [balRes, ledgerRes, plansRes] = await Promise.all([
        apiClient<CreditBalanceResponse>('/billing/balance'),
        apiClient<PageResponse<CreditLedgerResponse>>('/billing/ledger?page=0&size=20'),
        apiClient<PlanResponse[]>('/billing/plans'),
      ]);
      setBalance(balRes);
      setLedger(Array.isArray(ledgerRes?.content) ? ledgerRes.content : []);
      setPlans(Array.isArray(plansRes) ? plansRes : []);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "Billing ma'lumotlarini yuklab bo'lmadi");
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadBilling();
  }, [activeTenant?.id]);

  const handleCheckout = async (planCode?: string) => {
    setError(null);
    setSubmittingCheckout(true);
    try {
      const payload = planCode
        ? {
            planCode,
            provider: selectedProvider,
            currency: selectedProvider === 'STRIPE' ? 'USD' : 'UZS',
          }
        : {
            creditsAmount: selectedPack,
            provider: selectedProvider,
            currency: selectedProvider === 'STRIPE' ? 'USD' : 'UZS',
          };
      const res = await apiClient<CheckoutResponse>('/billing/checkout', {
        method: 'POST',
        body: JSON.stringify(payload),
      });
      setTopUpModalOpen(false);
      if (res.checkoutUrl) {
        window.location.href = res.checkoutUrl;
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : "To'lov sessiyasini yaratishda xatolik");
    } finally {
      setSubmittingCheckout(false);
    }
  };

  const handleRedeemPromo = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!promoCode.trim()) return;
    setError(null);
    setPromoMessage(null);
    try {
      const res = await apiClient<RedeemPromoResponse>('/billing/promo/redeem', {
        method: 'POST',
        body: JSON.stringify({ code: promoCode.trim() }),
      });
      setPromoMessage(res.message);
      setPromoCode('');
      await loadBilling();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : 'Promo kodni faollashtirib bo‘lmadi');
    }
  };

  return (
    <AppLayout>
      <div className="space-y-8 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              Billing va Kreditlar
            </h1>
            <p className="text-xs text-slate-500">Kredit balansi, tariflar va tranzaksiyalar tarixi</p>
          </div>

          <button
            type="button"
            onClick={() => setTopUpModalOpen(true)}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-gradient-to-r from-indigo-600 to-pink-600 text-white font-bold text-xs shadow-md hover:opacity-95"
          >
            <PlusCircle className="w-4 h-4" />
            <span>Kredit sotib olish</span>
          </button>
        </div>

        {error && (
          <div role="alert" className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 text-red-700 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {promoMessage && (
          <div className="p-4 rounded-2xl bg-emerald-50 dark:bg-emerald-950/40 border border-emerald-200 text-emerald-700 text-xs font-bold">
            {promoMessage}
          </div>
        )}

        <div className="grid grid-cols-1 md:grid-cols-2 gap-6">
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
            <div className="text-xs font-bold uppercase tracking-wider text-slate-400">Mavjud Balans</div>
            <div className="text-3xl sm:text-4xl font-black text-indigo-600 dark:text-indigo-400">
              {loading ? '—' : `${balance?.balance ?? 0} kredit`}
            </div>
            <div className="text-xs text-slate-500">
              Jami berilgan: {balance?.lifetimeGranted ?? 0} • Sarflangan: {balance?.lifetimeSpent ?? 0}
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
            <div className="flex items-center gap-2 text-xs font-bold uppercase tracking-wider text-slate-400">
              <Ticket className="w-4 h-4 text-indigo-500" />
              <span>Promo kod faollashtirish</span>
            </div>
            <form onSubmit={handleRedeemPromo} className="flex gap-2">
              <input
                type="text"
                value={promoCode}
                onChange={(e) => setPromoCode(e.target.value)}
                placeholder="PROMO2026"
                className="flex-1 px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
              />
              <button
                type="submit"
                className="px-4 py-2 rounded-xl bg-indigo-600 text-white font-bold text-xs hover:bg-indigo-700"
              >
                Qo‘llash
              </button>
            </form>
          </div>
        </div>

        {plans.length > 0 && (
          <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
            {plans.map((p) => (
              <div
                key={p.id}
                className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm space-y-3 text-xs"
              >
                <div className="font-black text-base text-slate-900 dark:text-white">{p.nameUz}</div>
                <div className="font-bold text-indigo-600">{p.monthlyPriceUzs.toLocaleString()} UZS / oy</div>
                <div className="text-slate-500 flex items-center gap-1">
                  <CheckCircle2 className="w-3.5 h-3.5 text-emerald-500" />
                  <span>Oylik {p.monthlyCredits} kredit</span>
                </div>
                <button
                  type="button"
                  onClick={() => void handleCheckout(p.code)}
                  disabled={submittingCheckout}
                  className="w-full py-2 rounded-xl bg-slate-100 dark:bg-slate-800 hover:bg-indigo-600 hover:text-white font-bold transition-colors"
                >
                  Tanlash ({p.code})
                </button>
              </div>
            ))}
          </div>
        )}

        <div className="bg-white dark:bg-slate-900 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
          <div className="p-6 border-b border-slate-100 dark:border-slate-800 flex items-center gap-2">
            <Receipt className="w-4 h-4 text-indigo-500" />
            <h3 className="font-extrabold text-base text-slate-900 dark:text-white">
              Kredit tranzaksiyalari jurnali (Ledger)
            </h3>
          </div>

          {loading ? (
            <div className="p-8 text-center text-xs text-slate-400">Yuklanmoqda...</div>
          ) : ledger.length === 0 ? (
            <div className="p-8 text-center text-xs text-slate-400">Hozircha tranzaksiyalar mavjud emas.</div>
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {ledger.map((tx) => (
                <div key={tx.id} className="p-4 sm:p-5 flex items-center justify-between gap-4 text-xs">
                  <div>
                    <div className="font-bold text-slate-900 dark:text-white">
                      {tx.description || tx.reason}
                    </div>
                    <div className="text-slate-400 mt-0.5">{new Date(tx.createdAt).toLocaleString()}</div>
                  </div>
                  <div className="text-right">
                    <div className={`font-black ${tx.delta >= 0 ? 'text-emerald-500' : 'text-slate-600 dark:text-slate-400'}`}>
                      {tx.delta >= 0 ? `+${tx.delta}` : tx.delta} kredit
                    </div>
                    <div className="text-slate-400 text-[11px]">Qoldiq: {tx.balanceAfter}</div>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>

        {topUpModalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 max-w-md w-full border border-slate-200 dark:border-slate-800 shadow-2xl space-y-5 text-xs">
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">Kredit paketini sotib olish</h3>

              <div className="space-y-2">
                {creditPacks.map((pk) => (
                  <button
                    key={pk.credits}
                    type="button"
                    onClick={() => setSelectedPack(pk.credits)}
                    className={`w-full p-3 rounded-xl border flex justify-between font-bold ${
                      selectedPack === pk.credits
                        ? 'border-indigo-600 bg-indigo-50/60 dark:bg-indigo-950/40'
                        : 'border-slate-200 dark:border-slate-700'
                    }`}
                  >
                    <span>{pk.credits} kredit</span>
                    <span>{pk.priceUZS}</span>
                  </button>
                ))}
              </div>

              <div className="grid grid-cols-3 gap-2">
                {(['PAYME', 'CLICK', 'STRIPE'] as const).map((prov) => (
                  <button
                    key={prov}
                    type="button"
                    onClick={() => setSelectedProvider(prov)}
                    className={`py-2 rounded-xl border font-bold ${
                      selectedProvider === prov
                        ? 'border-indigo-600 bg-indigo-600 text-white'
                        : 'border-slate-200 dark:border-slate-700'
                    }`}
                  >
                    {prov}
                  </button>
                ))}
              </div>

              <div className="flex justify-end gap-2 pt-2">
                <button
                  type="button"
                  onClick={() => setTopUpModalOpen(false)}
                  className="px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 font-bold"
                >
                  Bekor qilish
                </button>
                <button
                  type="button"
                  onClick={() => void handleCheckout()}
                  disabled={submittingCheckout}
                  className="px-5 py-2 rounded-xl bg-indigo-600 text-white font-bold disabled:opacity-50"
                >
                  {submittingCheckout ? 'Yo‘naltirilmoqda...' : 'To‘lovga o‘tish'}
                </button>
              </div>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
