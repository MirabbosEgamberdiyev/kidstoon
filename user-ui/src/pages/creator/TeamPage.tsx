import React, { useEffect, useState } from 'react';
import { UserPlus, AlertCircle } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';
import { apiClient } from '../../api/client';
import { useTranslation } from '../../i18n';
import { TenantMemberDto } from '../../types/api';

export const TeamPage: React.FC = () => {
  const { t } = useTranslation();
  const { activeTenant } = useAuth();
  const [members, setMembers] = useState<TenantMemberDto[]>([]);
  const [loadingList, setLoadingList] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [inviteModalOpen, setInviteModalOpen] = useState(false);
  const [inviteEmail, setInviteEmail] = useState('');
  const [inviteRole, setInviteRole] = useState('CREATOR');
  const [submitting, setSubmitting] = useState(false);

  const loadMembers = async () => {
    setLoadingList(true);
    setError(null);
    try {
      const list = await apiClient<TenantMemberDto[]>('/tenants/members');
      setMembers(Array.isArray(list) ? list : []);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('team_load_failed'));
    } finally {
      setLoadingList(false);
    }
  };

  useEffect(() => {
    void loadMembers();
  }, [activeTenant?.id]);

  const handleInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!inviteEmail.trim()) return;
    setError(null);
    setSubmitting(true);

    try {
      await apiClient('/tenants/invite', {
        method: 'POST',
        body: JSON.stringify({ email: inviteEmail.trim(), role: inviteRole }),
      });
      setInviteModalOpen(false);
      setInviteEmail('');
      await loadMembers();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('team_invite_failed'));
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              {t('team_title')}
            </h1>
            <p className="text-xs text-slate-500">
              “{activeTenant?.name || t('team_workspace_fallback')}” {t('team_colleagues_suffix')}
            </p>
          </div>

          <button
            type="button"
            onClick={() => setInviteModalOpen(true)}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-indigo-600 hover:bg-indigo-700 text-white font-bold text-xs shadow transition-colors"
          >
            <UserPlus className="w-4 h-4" />
            <span>{t('team_invite_btn')}</span>
          </button>
        </div>

        {error && (
          <div
            role="alert"
            className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-900 text-red-700 dark:text-red-300 text-xs flex items-center gap-2"
          >
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <div className="bg-white dark:bg-slate-900 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
          {loadingList ? (
            <div className="p-8 text-center text-xs text-slate-400">{t('team_loading')}</div>
          ) : members.length === 0 ? (
            <div className="p-8 text-center text-xs text-slate-400">{t('team_empty')}</div>
          ) : (
            <div className="divide-y divide-slate-100 dark:divide-slate-800">
              {members.map((mem) => (
                <div key={mem.id} className="p-5 flex items-center justify-between gap-4 text-xs">
                  <div className="flex items-center gap-3">
                    <div className="w-9 h-9 rounded-xl bg-indigo-100 dark:bg-indigo-900 text-indigo-600 dark:text-indigo-400 font-bold flex items-center justify-center">
                      {(mem.displayName || mem.email).charAt(0).toUpperCase()}
                    </div>
                    <div>
                      <div className="font-bold text-slate-900 dark:text-white">{mem.displayName}</div>
                      <div className="text-slate-400">{mem.email}</div>
                    </div>
                  </div>

                  <span
                    className={`px-2.5 py-0.5 rounded-full text-[10px] font-bold ${
                      mem.role === 'OWNER'
                        ? 'bg-amber-100 dark:bg-amber-950 text-amber-700 dark:text-amber-400'
                        : 'bg-indigo-100 dark:bg-indigo-950 text-indigo-700 dark:text-indigo-400'
                    }`}
                  >
                    {mem.role}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>

        {inviteModalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 max-w-md w-full border border-slate-200 dark:border-slate-800 shadow-2xl space-y-4">
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">
                {t('team_modal_title')}
              </h3>

              <form onSubmit={handleInvite} className="space-y-4 text-xs">
                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    {t('team_email_label')}
                  </label>
                  <input
                    type="email"
                    required
                    value={inviteEmail}
                    onChange={(e) => setInviteEmail(e.target.value)}
                    placeholder={t('team_email_ph')}
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    {t('team_role_label')}
                  </label>
                  <select
                    value={inviteRole}
                    onChange={(e) => setInviteRole(e.target.value)}
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                  >
                    <option value="CREATOR">CREATOR</option>
                    <option value="ADMIN">ADMIN</option>
                    <option value="VIEWER">VIEWER</option>
                  </select>
                </div>

                <div className="pt-2 flex items-center justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setInviteModalOpen(false)}
                    className="px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 font-bold"
                  >
                    {t('team_cancel')}
                  </button>
                  <button
                    type="submit"
                    disabled={submitting}
                    className="px-5 py-2 rounded-xl bg-indigo-600 text-white font-bold disabled:opacity-50"
                  >
                    {submitting ? t('team_sending') : t('team_send')}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
