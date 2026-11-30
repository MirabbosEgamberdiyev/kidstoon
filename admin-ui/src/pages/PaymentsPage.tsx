import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { PaymentOrder, RevenueReport, PaymentOrderStatus } from '../types';
import { useTranslation } from '../i18n';
import type { TranslationKey } from '../i18n/translations';
import { CreditCard, DollarSign, RotateCcw, Search, CheckCircle2, XCircle, Clock, X } from 'lucide-react';

const STATUS_KEYS: Record<string, TranslationKey> = {
  PERFORMED: 'payments.status.PERFORMED',
  WAITING_PAYMENT: 'payments.status.WAITING_PAYMENT',
  CANCELLED: 'payments.status.CANCELLED',
};

export const PaymentsPage: React.FC = () => {
  const { t, formatDate, formatNumber, formatCurrency } = useTranslation();
  const statusLabel = (s: string) => (STATUS_KEYS[s] ? t(STATUS_KEYS[s]) : s);
  const [payments, setPayments] = useState<PaymentOrder[]>([]);
  const [revenue, setRevenue] = useState<RevenueReport | null>(null);
  const [statusFilter, setStatusFilter] = useState<PaymentOrderStatus | ''>('');
  const [isLoading, setIsLoading] = useState(true);

  // Refund modal state
  const [refundingOrder, setRefundingOrder] = useState<PaymentOrder | null>(null);
  const [refundReason, setRefundReason] = useState('');
  const [isRefunding, setIsRefunding] = useState(false);

  const loadData = async () => {
    try {
      setIsLoading(true);
      const [pRes, rRes] = await Promise.all([
        staffApi.listPayments(statusFilter ? (statusFilter as PaymentOrderStatus) : undefined),
        staffApi.getRevenueReport(),
      ]);
      setPayments(pRes.content || []);
      setRevenue(rRes);
    } catch (err) {
      console.error('Failed to load payment orders', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadData();
  }, [statusFilter]);

  const handleRefund = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!refundingOrder || refundReason.trim().length < 5) return;
    setIsRefunding(true);
    try {
      await staffApi.refundPayment(refundingOrder.id, refundReason);
      setRefundingOrder(null);
      setRefundReason('');
      await loadData();
    } catch (err) {
      console.error('Failed to refund payment', err);
    } finally {
      setIsRefunding(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('payments.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('payments.subtitle')}
          </p>
        </div>
      </div>

      {/* Revenue Summary Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('payments.card.uzs')}</span>
          <div className="text-2xl font-bold text-emerald-400 mt-2">
            {formatCurrency(Number(revenue?.totalUzs ?? 0), 'UZS')}
          </div>
          <div className="text-xs text-slate-500 mt-1">{t('payments.card.uzsHint')}</div>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('payments.card.usd')}</span>
          <div className="text-2xl font-bold text-emerald-400 mt-2">
            {formatCurrency(Number(revenue?.totalUsd ?? 0), 'USD')}
          </div>
          <div className="text-xs text-slate-500 mt-1">{t('payments.card.usdHint')}</div>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('payments.card.credits')}</span>
          <div className="text-2xl font-bold text-amber-400 mt-2">
            {formatNumber(Number(revenue?.totalCreditsPurchased ?? 0))}
          </div>
          <div className="text-xs text-slate-500 mt-1">{t('payments.card.creditsHint')}</div>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl p-5">
          <span className="text-xs font-semibold uppercase tracking-wider text-slate-400">{t('payments.card.settled')}</span>
          <div className="text-2xl font-bold text-white mt-2">
            {revenue?.successfulOrdersCount ?? 0}
          </div>
          <div className="text-xs text-slate-500 mt-1">{t('payments.card.settledHint')}</div>
        </div>
      </div>

      {/* Filters and Table */}
      <div className="space-y-4">
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex flex-wrap gap-2 items-center">
          <span className="text-xs uppercase font-semibold text-slate-400 mr-2">{t('payments.filter.label')}</span>
          {['', 'PERFORMED', 'WAITING_PAYMENT', 'CANCELLED'].map((st) => (
            <button
              key={st}
              onClick={() => setStatusFilter(st as PaymentOrderStatus)}
              className={`px-3 py-1 rounded-lg text-xs font-semibold transition ${
                statusFilter === st
                  ? 'bg-indigo-600 text-white'
                  : 'bg-slate-950 text-slate-400 hover:text-slate-200 border border-slate-800'
              }`}
            >
              {st ? statusLabel(st) : t('common.all')}
            </button>
          ))}
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
          <div className="overflow-x-auto">
            <table className="w-full text-left text-sm text-slate-300">
              <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
                <tr>
                  <th className="px-6 py-3.5">{t('payments.col.orderId')}</th>
                  <th className="px-6 py-3.5">{t('payments.col.tenant')}</th>
                  <th className="px-6 py-3.5">{t('payments.col.provider')}</th>
                  <th className="px-6 py-3.5">{t('payments.col.amount')}</th>
                  <th className="px-6 py-3.5">{t('payments.col.credits')}</th>
                  <th className="px-6 py-3.5">{t('payments.col.status')}</th>
                  <th className="px-6 py-3.5">{t('payments.col.date')}</th>
                  <th className="px-6 py-3.5 text-right">{t('payments.col.actions')}</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-800/60">
                {isLoading ? (
                  <tr>
                    <td colSpan={8} className="px-6 py-12 text-center text-slate-500">
                      {t('payments.loading')}
                    </td>
                  </tr>
                ) : payments.length === 0 ? (
                  <tr>
                    <td colSpan={8} className="px-6 py-12 text-center text-slate-500">
                      {t('payments.empty')}
                    </td>
                  </tr>
                ) : (
                  payments.map((p) => (
                    <tr key={p.id} className="hover:bg-slate-850/40 transition">
                      <td className="px-6 py-4 font-mono text-xs text-indigo-400">
                        {p.id.substring(0, 13)}...
                      </td>
                      <td className="px-6 py-4 font-semibold text-white">
                        {p.tenantName || t('payments.defaultTenant')}
                      </td>
                      <td className="px-6 py-4">
                        <span className="px-2 py-0.5 rounded text-xs font-bold uppercase bg-slate-800 text-slate-200 border border-slate-700">
                          {p.provider}
                        </span>
                      </td>
                      <td className="px-6 py-4 font-semibold text-emerald-400">
                        {formatCurrency(Number(p.amount), p.currency)}
                      </td>
                      <td className="px-6 py-4 font-bold text-amber-400">
                        +{p.creditsAmount || 0}
                      </td>
                      <td className="px-6 py-4">
                        {p.status === 'PERFORMED' ? (
                          <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                            <CheckCircle2 className="w-3 h-3" />
                            <span>{statusLabel('PERFORMED')}</span>
                          </span>
                        ) : p.status === 'CANCELLED' ? (
                          <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-rose-500/10 text-rose-400 border border-rose-500/20">
                            <XCircle className="w-3 h-3" />
                            <span>{t('payments.status.REFUNDED')}</span>
                          </span>
                        ) : (
                          <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-amber-500/10 text-amber-400 border border-amber-500/20">
                            <Clock className="w-3 h-3" />
                            <span>{statusLabel(p.status)}</span>
                          </span>
                        )}
                      </td>
                      <td className="px-6 py-4 text-xs text-slate-400 font-mono">
                        {formatDate(p.createdAt, '')}
                      </td>
                      <td className="px-6 py-4 text-right">
                        {p.status === 'PERFORMED' && (
                          <button
                            onClick={() => {
                              setRefundingOrder(p);
                              setRefundReason('');
                            }}
                            className="inline-flex items-center space-x-1 px-2.5 py-1 bg-slate-800 hover:bg-rose-500/20 text-rose-400 border border-slate-700 rounded text-xs font-semibold transition"
                          >
                            <RotateCcw className="w-3 h-3" />
                            <span>{t('payments.refund')}</span>
                          </button>
                        )}
                      </td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      </div>

      {/* Refund Modal */}
      {refundingOrder && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setRefundingOrder(null)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleRefund} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('payments.modal.title')}</h3>
              <p className="text-xs text-slate-400">
                {t('payments.modal.refunding', {
                  amount: formatCurrency(Number(refundingOrder.amount), refundingOrder.currency),
                  orderId: refundingOrder.id,
                })}
              </p>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('payments.modal.reasonLabel')}
                </label>
                <textarea
                  required
                  minLength={5}
                  rows={3}
                  placeholder={t('payments.modal.reasonPlaceholder')}
                  value={refundReason}
                  onChange={(e) => setRefundReason(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100 placeholder-slate-600 focus:outline-none focus:border-indigo-500"
                ></textarea>
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setRefundingOrder(null)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.close')}
                </button>
                <button
                  type="submit"
                  disabled={isRefunding || refundReason.trim().length < 5}
                  className="flex-1 bg-rose-600 hover:bg-rose-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isRefunding ? t('payments.modal.processing') : t('payments.modal.confirm')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
