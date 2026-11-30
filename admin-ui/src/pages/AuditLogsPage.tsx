import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { StaffAuditLog } from '../types';
import { ScrollText, Shield, Eye, Clock, X, Code } from 'lucide-react';
import { useTranslation } from '../i18n';

export const AuditLogsPage: React.FC = () => {
  const { t, formatDateTime } = useTranslation();
  const [logs, setLogs] = useState<StaffAuditLog[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(1);
  const [isLoading, setIsLoading] = useState(true);

  // Detail view modal
  const [selectedLog, setSelectedLog] = useState<StaffAuditLog | null>(null);

  const loadLogs = async (pageIndex: number) => {
    try {
      setIsLoading(true);
      const res = await staffApi.getAuditLogs(pageIndex, 25);
      setLogs(res.content || []);
      setTotalPages(res.totalPages || 1);
      setPage(pageIndex);
    } catch (err) {
      console.error('Failed to load audit logs', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadLogs(0);
  }, []);

  const getActionBadgeColor = (action: string) => {
    if (action.includes('SUSPEND')) return 'bg-rose-500/10 text-rose-400 border-rose-500/20';
    if (action.includes('REFUND')) return 'bg-amber-500/10 text-amber-400 border-amber-500/20';
    if (action.includes('IMPERSONATION')) return 'bg-purple-500/10 text-purple-400 border-purple-500/20';
    if (action.includes('CREDIT')) return 'bg-emerald-500/10 text-emerald-400 border-emerald-500/20';
    return 'bg-indigo-500/10 text-indigo-400 border-indigo-500/20';
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('audit.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('audit.subtitle')}
          </p>
        </div>
      </div>

      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-300">
            <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
              <tr>
                <th className="px-6 py-3.5">{t('audit.col.timestamp')}</th>
                <th className="px-6 py-3.5">{t('audit.col.operator')}</th>
                <th className="px-6 py-3.5">{t('audit.col.action')}</th>
                <th className="px-6 py-3.5">{t('audit.col.tenant')}</th>
                <th className="px-6 py-3.5">{t('audit.col.ip')}</th>
                <th className="px-6 py-3.5">{t('audit.col.reason')}</th>
                <th className="px-6 py-3.5 text-right">{t('audit.col.details')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {isLoading ? (
                <tr>
                  <td colSpan={7} className="px-6 py-12 text-center text-slate-500">
                    {t('audit.loading')}
                  </td>
                </tr>
              ) : logs.length === 0 ? (
                <tr>
                  <td colSpan={7} className="px-6 py-12 text-center text-slate-500">
                    {t('audit.empty')}
                  </td>
                </tr>
              ) : (
                logs.map((log) => (
                  <tr key={log.id} className="hover:bg-slate-850/40 transition">
                    <td className="px-6 py-4 font-mono text-xs text-slate-400">
                      {formatDateTime(log.createdAt)}
                    </td>
                    <td className="px-6 py-4 font-semibold text-white">
                      {log.staffUser?.email || t('audit.system')}
                    </td>
                    <td className="px-6 py-4">
                      <span
                        className={`px-2 py-0.5 rounded text-[10px] font-bold uppercase border ${getActionBadgeColor(
                          log.action
                        )}`}
                      >
                        {log.action}
                      </span>
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-300">
                      {log.targetTenant?.name || '-'}
                    </td>
                    <td className="px-6 py-4 font-mono text-xs text-slate-500">
                      {log.ip || '127.0.0.1'}
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-300 max-w-xs truncate" title={log.reason}>
                      "{log.reason}"
                    </td>
                    <td className="px-6 py-4 text-right">
                      {log.details && (
                        <button
                          onClick={() => setSelectedLog(log)}
                          title={t('audit.viewDetails')}
                          className="p-1.5 bg-slate-800 hover:bg-slate-750 text-indigo-400 rounded text-xs transition"
                        >
                          <Code className="w-4 h-4" />
                        </button>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>

        {/* Pagination */}
        {totalPages > 1 && (
          <div className="px-6 py-4 border-t border-slate-800 flex justify-between items-center text-xs text-slate-400">
            <span>{t('common.page', { page: page + 1, total: totalPages })}</span>
            <div className="space-x-2">
              <button
                disabled={page <= 0}
                onClick={() => loadLogs(page - 1)}
                className="px-3 py-1 bg-slate-800 hover:bg-slate-700 disabled:opacity-50 rounded"
              >
                {t('common.previous')}
              </button>
              <button
                disabled={page >= totalPages - 1}
                onClick={() => loadLogs(page + 1)}
                className="px-3 py-1 bg-slate-800 hover:bg-slate-700 disabled:opacity-50 rounded"
              >
                {t('common.next')}
              </button>
            </div>
          </div>
        )}
      </div>

      {/* Details Modal */}
      {selectedLog && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-lg w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setSelectedLog(null)}
              aria-label={t('common.close')}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <h3 className="text-lg font-bold text-white mb-2">{t('audit.inspector')}</h3>
            <div className="space-y-2 text-xs text-slate-400 mb-4">
              <div>{t('audit.action')} <strong className="text-white">{selectedLog.action}</strong></div>
              <div>{t('audit.staffMember')} <strong className="text-white">{selectedLog.staffUser?.email}</strong></div>
              <div>{t('audit.reason')} <strong className="text-white">"{selectedLog.reason}"</strong></div>
            </div>

            <div className="bg-slate-950 p-4 rounded-xl border border-slate-800 font-mono text-xs text-indigo-300 overflow-x-auto max-h-60">
              <pre>{JSON.stringify(JSON.parse(selectedLog.details || '{}'), null, 2)}</pre>
            </div>

            <div className="mt-5 flex justify-end">
              <button
                onClick={() => setSelectedLog(null)}
                className="px-4 py-2 bg-slate-800 hover:bg-slate-700 text-white rounded-lg text-sm"
              >
                {t('common.close')}
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
};
