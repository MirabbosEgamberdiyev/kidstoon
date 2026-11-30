import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { Tenant, TenantDetailResponse } from '../types';
import { useStaffAuth } from '../context/StaffAuthContext';
import { useTranslation, TranslationKey } from '../i18n';
import {
  Building2,
  Search,
  Eye,
  AlertTriangle,
  CheckCircle2,
  XCircle,
  Coins,
  Shield,
  Layers,
  X,
} from 'lucide-react';

const statusFilterKeys: Record<'ALL' | 'ACTIVE' | 'SUSPENDED', TranslationKey> = {
  ALL: 'tenants.filter.all',
  ACTIVE: 'tenants.filter.active',
  SUSPENDED: 'tenants.filter.suspended',
};

export const TenantsPage: React.FC = () => {
  const { startImpersonation } = useStaffAuth();
  const { t: tr, formatDate } = useTranslation();
  const [tenants, setTenants] = useState<Tenant[]>([]);
  const [searchTerm, setSearchTerm] = useState('');
  const [statusFilter, setStatusFilter] = useState<'ALL' | 'ACTIVE' | 'SUSPENDED'>('ALL');
  const [isLoading, setIsLoading] = useState(true);

  // Active Modals state
  const [selectedTenant, setSelectedTenant] = useState<Tenant | null>(null);
  const [modalType, setModalType] = useState<
    'DETAIL' | 'SUSPEND' | 'UNSUSPEND' | 'CHANGE_PLAN' | 'ADJUST_CREDITS' | 'IMPERSONATE' | null
  >(null);

  const [detailData, setDetailData] = useState<TenantDetailResponse | null>(null);
  const [reason, setReason] = useState('');
  const [selectedPlan, setSelectedPlan] = useState('creator');
  const [creditDelta, setCreditDelta] = useState<number>(50);
  const [actionLoading, setActionLoading] = useState(false);
  const [feedbackMsg, setFeedbackMsg] = useState<{ type: 'success' | 'error'; text: string } | null>(null);

  const loadTenants = async () => {
    try {
      setIsLoading(true);
      const data = await staffApi.listTenants();
      setTenants(data);
    } catch (err) {
      console.error('Failed to load tenants', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadTenants();
  }, []);

  const openDetailModal = async (tenant: Tenant) => {
    setSelectedTenant(tenant);
    setModalType('DETAIL');
    try {
      const res = await staffApi.getTenant(tenant.id);
      setDetailData(res);
    } catch (err) {
      console.error('Failed to get tenant detail', err);
    }
  };

  const handleActionSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!selectedTenant) return;
    if (modalType !== 'DETAIL' && (!reason || reason.trim().length < 5)) {
      setFeedbackMsg({ type: 'error', text: tr('tenants.msg.reasonTooShort') });
      return;
    }

    setActionLoading(true);
    setFeedbackMsg(null);

    try {
      if (modalType === 'SUSPEND') {
        await staffApi.suspendTenant(selectedTenant.id, reason);
        setFeedbackMsg({ type: 'success', text: tr('tenants.msg.suspended', { name: selectedTenant.name }) });
      } else if (modalType === 'UNSUSPEND') {
        await staffApi.unsuspendTenant(selectedTenant.id, reason);
        setFeedbackMsg({ type: 'success', text: tr('tenants.msg.reactivated', { name: selectedTenant.name }) });
      } else if (modalType === 'CHANGE_PLAN') {
        await staffApi.changeTenantPlan(selectedTenant.id, selectedPlan, reason);
        setFeedbackMsg({ type: 'success', text: tr('tenants.msg.planChanged', { plan: selectedPlan }) });
      } else if (modalType === 'ADJUST_CREDITS') {
        await staffApi.adjustCredits(selectedTenant.id, creditDelta, reason);
        setFeedbackMsg({ type: 'success', text: tr('tenants.msg.creditsAdjusted', { delta: `${creditDelta > 0 ? '+' : ''}${creditDelta}` }) });
      } else if (modalType === 'IMPERSONATE') {
        await startImpersonation(selectedTenant.id, selectedTenant.name, reason);
        setModalType(null);
        return;
      }

      await loadTenants();
      setTimeout(() => {
        setModalType(null);
        setReason('');
        setFeedbackMsg(null);
      }, 1200);
    } catch (err: unknown) {
      setFeedbackMsg({ type: 'error', text: err instanceof Error ? err.message : tr('tenants.msg.operationFailed') });
    } finally {
      setActionLoading(false);
    }
  };

  const filteredTenants = tenants.filter((t) => {
    const matchesSearch =
      t.name.toLowerCase().includes(searchTerm.toLowerCase()) ||
      t.slug.toLowerCase().includes(searchTerm.toLowerCase()) ||
      t.id.toLowerCase().includes(searchTerm.toLowerCase());
    const matchesStatus = statusFilter === 'ALL' || t.status === statusFilter;
    return matchesSearch && matchesStatus;
  });

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{tr('tenants.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {tr('tenants.subtitle')}
          </p>
        </div>
      </div>

      {/* Filters */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-4 flex flex-col sm:flex-row gap-4 justify-between items-center">
        <div className="relative w-full sm:w-80">
          <Search className="w-4 h-4 text-slate-500 absolute left-3 top-3" />
          <input
            type="text"
            placeholder={tr('tenants.searchPlaceholder')}
            value={searchTerm}
            onChange={(e) => setSearchTerm(e.target.value)}
            className="w-full bg-slate-950 border border-slate-800 rounded-lg pl-9 pr-4 py-2 text-sm text-slate-200 placeholder-slate-500 focus:outline-none focus:border-indigo-500 transition"
          />
        </div>

        <div className="flex items-center space-x-2 w-full sm:w-auto">
          {(['ALL', 'ACTIVE', 'SUSPENDED'] as const).map((status) => (
            <button
              key={status}
              onClick={() => setStatusFilter(status)}
              className={`px-3 py-1.5 rounded-lg text-xs font-semibold transition ${
                statusFilter === status
                  ? 'bg-indigo-600 text-white'
                  : 'bg-slate-950 text-slate-400 hover:text-slate-200 border border-slate-800'
              }`}
            >
              {tr(statusFilterKeys[status])}
            </button>
          ))}
        </div>
      </div>

      {/* Tenants Table */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-300">
            <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
              <tr>
                <th className="px-6 py-3.5">{tr('tenants.col.tenant')}</th>
                <th className="px-6 py-3.5">{tr('tenants.col.plan')}</th>
                <th className="px-6 py-3.5">{tr('tenants.col.status')}</th>
                <th className="px-6 py-3.5">{tr('tenants.col.strikes')}</th>
                <th className="px-6 py-3.5">{tr('tenants.col.created')}</th>
                <th className="px-6 py-3.5 text-right">{tr('tenants.col.actions')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {isLoading ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {tr('tenants.loading')}
                  </td>
                </tr>
              ) : filteredTenants.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {tr('tenants.empty')}
                  </td>
                </tr>
              ) : (
                filteredTenants.map((t) => (
                  <tr key={t.id} className="hover:bg-slate-850/40 transition">
                    <td className="px-6 py-4">
                      <div className="flex items-center space-x-3">
                        <div className="w-8 h-8 rounded-lg bg-indigo-600/10 border border-indigo-500/20 text-indigo-400 flex items-center justify-center font-bold text-xs">
                          {t.name.substring(0, 2).toUpperCase()}
                        </div>
                        <div>
                          <div className="font-semibold text-white">{t.name}</div>
                          <div className="text-xs text-slate-500 font-mono">{t.slug}</div>
                        </div>
                      </div>
                    </td>
                    <td className="px-6 py-4">
                      <span className="px-2 py-0.5 rounded text-xs font-semibold uppercase bg-slate-800 text-indigo-300 border border-slate-700">
                        {t.planId || 'FREE'}
                      </span>
                    </td>
                    <td className="px-6 py-4">
                      {t.status === 'ACTIVE' ? (
                        <span className="inline-flex items-center space-x-1.5 px-2 py-0.5 rounded-full text-xs font-semibold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                          <CheckCircle2 className="w-3 h-3" />
                          <span>{tr('tenants.status.active')}</span>
                        </span>
                      ) : (
                        <span className="inline-flex items-center space-x-1.5 px-2 py-0.5 rounded-full text-xs font-semibold bg-rose-500/10 text-rose-400 border border-rose-500/20">
                          <XCircle className="w-3 h-3" />
                          <span>{tr('tenants.status.suspended')}</span>
                        </span>
                      )}
                    </td>
                    <td className="px-6 py-4">
                      {t.flaggedForReview || (t.violationStrikes && t.violationStrikes > 0) ? (
                        <span className="inline-flex items-center space-x-1 text-xs text-amber-400 font-semibold">
                          <AlertTriangle className="w-3.5 h-3.5" />
                          <span>{tr('tenants.strikesCount', { count: t.violationStrikes || 1 })}</span>
                        </span>
                      ) : (
                        <span className="text-xs text-slate-500">0</span>
                      )}
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-400 font-mono">
                      {formatDate(t.createdAt)}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <div className="flex items-center justify-end space-x-2">
                        <button
                          onClick={() => openDetailModal(t)}
                          title={tr('tenants.action.viewDetails')}
                          className="p-1.5 bg-slate-800 hover:bg-slate-700 text-slate-300 rounded text-xs transition"
                        >
                          <Eye className="w-4 h-4" />
                        </button>

                        <button
                          onClick={() => {
                            setSelectedTenant(t);
                            setModalType('ADJUST_CREDITS');
                            setReason('');
                          }}
                          title={tr('tenants.action.adjustCredits')}
                          className="p-1.5 bg-slate-800 hover:bg-indigo-600/30 text-indigo-400 rounded text-xs transition"
                        >
                          <Coins className="w-4 h-4" />
                        </button>

                        <button
                          onClick={() => {
                            setSelectedTenant(t);
                            setSelectedPlan(t.planId || 'creator');
                            setModalType('CHANGE_PLAN');
                            setReason('');
                          }}
                          title={tr('tenants.action.changePlan')}
                          className="p-1.5 bg-slate-800 hover:bg-slate-700 text-slate-300 rounded text-xs transition"
                        >
                          <Layers className="w-4 h-4" />
                        </button>

                        {t.status === 'ACTIVE' ? (
                          <button
                            onClick={() => {
                              setSelectedTenant(t);
                              setModalType('SUSPEND');
                              setReason('');
                            }}
                            title={tr('tenants.action.suspend')}
                            className="p-1.5 bg-slate-800 hover:bg-rose-500/20 text-rose-400 rounded text-xs transition"
                          >
                            <XCircle className="w-4 h-4" />
                          </button>
                        ) : (
                          <button
                            onClick={() => {
                              setSelectedTenant(t);
                              setModalType('UNSUSPEND');
                              setReason('');
                            }}
                            title={tr('tenants.action.unsuspend')}
                            className="p-1.5 bg-slate-800 hover:bg-emerald-500/20 text-emerald-400 rounded text-xs transition"
                          >
                            <CheckCircle2 className="w-4 h-4" />
                          </button>
                        )}

                        <button
                          onClick={() => {
                            setSelectedTenant(t);
                            setModalType('IMPERSONATE');
                            setReason('');
                          }}
                          title={tr('tenants.action.impersonate')}
                          className="p-1.5 bg-amber-500/10 hover:bg-amber-500/20 text-amber-400 border border-amber-500/30 rounded text-xs transition"
                        >
                          <Shield className="w-4 h-4" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Action Modals */}
      {modalType && selectedTenant && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-lg w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setModalType(null)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            {modalType === 'DETAIL' && (
              <div className="space-y-4">
                <h3 className="text-lg font-bold text-white">{tr('tenants.detail.title')}</h3>
                <div className="p-4 bg-slate-950 rounded-xl space-y-3 text-sm">
                  <div className="flex justify-between">
                    <span className="text-slate-400">{tr('tenants.detail.name')}</span>
                    <span className="font-semibold text-white">{selectedTenant.name}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">{tr('tenants.detail.slug')}</span>
                    <span className="font-mono text-slate-200">{selectedTenant.slug}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">{tr('tenants.detail.planTier')}</span>
                    <span className="font-semibold text-indigo-400 uppercase">{selectedTenant.planId}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">{tr('tenants.detail.creditBalance')}</span>
                    <span className="font-bold text-amber-400">{detailData ? tr('tenants.detail.creditsValue', { count: detailData.creditBalance }) : '...'}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">{tr('tenants.detail.videos')}</span>
                    <span className="text-slate-200">{detailData?.totalVideosCount ?? '...'}</span>
                  </div>
                  <div className="flex justify-between">
                    <span className="text-slate-400">{tr('tenants.detail.members')}</span>
                    <span className="text-slate-200">{detailData?.totalMembersCount ?? '...'}</span>
                  </div>
                </div>
                <div className="pt-2 flex justify-end">
                  <button
                    onClick={() => setModalType(null)}
                    className="px-4 py-2 bg-slate-800 hover:bg-slate-700 text-white rounded-lg text-sm"
                  >
                    {tr('common.close')}
                  </button>
                </div>
              </div>
            )}

            {modalType !== 'DETAIL' && (
              <form onSubmit={handleActionSubmit} className="space-y-4">
                <h3 className="text-lg font-bold text-white">
                  {modalType === 'SUSPEND' && tr('tenants.modal.suspendTitle', { name: selectedTenant.name })}
                  {modalType === 'UNSUSPEND' && tr('tenants.modal.unsuspendTitle', { name: selectedTenant.name })}
                  {modalType === 'CHANGE_PLAN' && tr('tenants.modal.changePlanTitle', { name: selectedTenant.name })}
                  {modalType === 'ADJUST_CREDITS' && tr('tenants.modal.adjustCreditsTitle', { name: selectedTenant.name })}
                  {modalType === 'IMPERSONATE' && tr('tenants.modal.impersonateTitle', { name: selectedTenant.name })}
                </h3>

                {feedbackMsg && (
                  <div
                    className={`p-3 rounded-lg text-xs font-semibold ${
                      feedbackMsg.type === 'success'
                        ? 'bg-emerald-500/10 text-emerald-400 border border-emerald-500/20'
                        : 'bg-rose-500/10 text-rose-400 border border-rose-500/20'
                    }`}
                  >
                    {feedbackMsg.text}
                  </div>
                )}

                {modalType === 'CHANGE_PLAN' && (
                  <div>
                    <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                      {tr('tenants.form.newPlan')}
                    </label>
                    <select
                      value={selectedPlan}
                      onChange={(e) => setSelectedPlan(e.target.value)}
                      className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                    >
                      <option value="free">{tr('tenants.plan.free')}</option>
                      <option value="creator">{tr('tenants.plan.creator')}</option>
                      <option value="studio">{tr('tenants.plan.studio')}</option>
                      <option value="enterprise">{tr('tenants.plan.enterprise')}</option>
                    </select>
                  </div>
                )}

                {modalType === 'ADJUST_CREDITS' && (
                  <div>
                    <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                      {tr('tenants.form.creditDelta')}
                    </label>
                    <input
                      type="number"
                      required
                      value={creditDelta}
                      onChange={(e) => setCreditDelta(parseInt(e.target.value) || 0)}
                      className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                    />
                  </div>
                )}

                <div>
                  <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                    {tr('tenants.form.reason')}
                  </label>
                  <textarea
                    required
                    minLength={5}
                    rows={3}
                    placeholder={tr('tenants.form.reasonPlaceholder')}
                    value={reason}
                    onChange={(e) => setReason(e.target.value)}
                    className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100 placeholder-slate-600 focus:outline-none focus:border-indigo-500"
                  ></textarea>
                </div>

                <div className="flex space-x-3 pt-2">
                  <button
                    type="button"
                    onClick={() => setModalType(null)}
                    className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                  >
                    {tr('common.cancel')}
                  </button>
                  <button
                    type="submit"
                    disabled={actionLoading || reason.trim().length < 5}
                    className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                  >
                    {actionLoading ? tr('tenants.form.processing') : tr('tenants.form.confirmAction')}
                  </button>
                </div>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
};
