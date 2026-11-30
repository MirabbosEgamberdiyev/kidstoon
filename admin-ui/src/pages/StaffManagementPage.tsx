import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { StaffUser, StaffRole, StaffUserStatus } from '../types';
import { UserCheck, Plus, Shield, CheckCircle2, XCircle, KeyRound, X } from 'lucide-react';
import { useTranslation } from '../i18n';
import type { TranslationKey } from '../i18n';

export const StaffManagementPage: React.FC = () => {
  const { t, formatDate } = useTranslation();
  const [staffUsers, setStaffUsers] = useState<StaffUser[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  // Invite modal
  const [showInviteModal, setShowInviteModal] = useState(false);
  const [email, setEmail] = useState('');
  const [displayName, setDisplayName] = useState('');
  const [role, setRole] = useState<StaffRole>('SUPPORT');
  const [password, setPassword] = useState('');
  const [isSubmitting, setIsSubmitting] = useState(false);

  // Change Role modal
  const [editingUser, setEditingUser] = useState<StaffUser | null>(null);
  const [newRole, setNewRole] = useState<StaffRole>('SUPPORT');

  const loadStaffUsers = async () => {
    try {
      setIsLoading(true);
      const res = await staffApi.listStaffUsers();
      setStaffUsers(res || []);
    } catch (err) {
      console.error('Failed to load staff users', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadStaffUsers();
  }, []);

  const handleCreateUser = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!email || !password) return;
    setIsSubmitting(true);
    try {
      await staffApi.createStaffUser({
        email,
        displayName: displayName || email,
        role,
        passwordHash: password,
      });
      setShowInviteModal(false);
      setEmail('');
      setDisplayName('');
      setPassword('');
      await loadStaffUsers();
    } catch (err) {
      console.error('Failed to create staff user', err);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleUpdateRole = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingUser) return;
    try {
      await staffApi.updateStaffRole(editingUser.id, newRole);
      setEditingUser(null);
      await loadStaffUsers();
    } catch (err) {
      console.error('Failed to update staff role', err);
    }
  };

  const handleToggleStatus = async (user: StaffUser) => {
    const nextStatus: StaffUserStatus = user.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    try {
      await staffApi.updateStaffStatus(user.id, nextStatus);
      await loadStaffUsers();
    } catch (err) {
      console.error('Failed to toggle staff status', err);
    }
  };

  const roleLabel = (r: string) => {
    const k = ('staff.role.' + r) as TranslationKey;
    const v = t(k);
    return v === k ? r : v;
  };

  const getRoleBadgeColor = (r: StaffRole) => {
    switch (r) {
      case 'SUPERADMIN':
        return 'bg-rose-500/10 text-rose-400 border-rose-500/20';
      case 'FINANCE':
        return 'bg-emerald-500/10 text-emerald-400 border-emerald-500/20';
      case 'MODERATOR':
        return 'bg-amber-500/10 text-amber-400 border-amber-500/20';
      case 'SUPPORT':
        return 'bg-sky-500/10 text-sky-400 border-sky-500/20';
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('staff.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('staff.subtitle')}
          </p>
        </div>

        <button
          onClick={() => setShowInviteModal(true)}
          className="flex items-center space-x-2 px-4 py-2 bg-indigo-600 hover:bg-indigo-500 text-white rounded-lg text-xs font-semibold transition"
        >
          <Plus className="w-4 h-4" />
          {t('staff.add')}
        </button>
      </div>

      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-300">
            <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
              <tr>
                <th className="px-6 py-3.5">{t('staff.col.operator')}</th>
                <th className="px-6 py-3.5">{t('staff.col.role')}</th>
                <th className="px-6 py-3.5">{t('staff.col.security')}</th>
                <th className="px-6 py-3.5">{t('common.status')}</th>
                <th className="px-6 py-3.5">{t('staff.col.created')}</th>
                <th className="px-6 py-3.5 text-right">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {isLoading ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {t('staff.loading')}
                  </td>
                </tr>
              ) : staffUsers.length === 0 ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {t('staff.empty')}
                  </td>
                </tr>
              ) : (
                staffUsers.map((u) => (
                  <tr key={u.id} className="hover:bg-slate-850/40 transition">
                    <td className="px-6 py-4">
                      <div className="font-semibold text-white">{u.displayName || u.email}</div>
                      <div className="text-xs text-slate-400 font-mono">{u.email}</div>
                    </td>
                    <td className="px-6 py-4">
                      <span
                        className={`px-2.5 py-0.5 rounded text-xs font-bold uppercase border ${getRoleBadgeColor(
                          u.role
                        )}`}
                      >
                        {roleLabel(u.role)}
                      </span>
                    </td>
                    <td className="px-6 py-4">
                      <span className="inline-flex items-center space-x-1.5 text-xs text-emerald-400 font-medium">
                        <KeyRound className="w-3.5 h-3.5" />
                        <span>{t('staff.mfaEnforced')}</span>
                      </span>
                    </td>
                    <td className="px-6 py-4">
                      {u.status === 'ACTIVE' ? (
                        <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
                          <CheckCircle2 className="w-3 h-3" />
                          <span>{t('staff.status.ACTIVE')}</span>
                        </span>
                      ) : (
                        <span className="inline-flex items-center space-x-1 px-2 py-0.5 rounded-full text-xs font-semibold bg-rose-500/10 text-rose-400 border border-rose-500/20">
                          <XCircle className="w-3 h-3" />
                          <span>{t('staff.status.SUSPENDED')}</span>
                        </span>
                      )}
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-400 font-mono">
                      {formatDate(u.createdAt, t('staff.recent'))}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <div className="flex items-center justify-end space-x-2">
                        <button
                          onClick={() => {
                            setEditingUser(u);
                            setNewRole(u.role);
                          }}
                          className="px-2.5 py-1 bg-slate-800 hover:bg-slate-750 text-indigo-400 rounded text-xs font-semibold transition"
                        >
                          {t('staff.changeRole')}
                        </button>
                        <button
                          onClick={() => handleToggleStatus(u)}
                          className={`px-2.5 py-1 rounded text-xs font-semibold transition ${
                            u.status === 'ACTIVE'
                              ? 'bg-rose-500/10 hover:bg-rose-500/20 text-rose-400 border border-rose-500/30'
                              : 'bg-emerald-500/10 hover:bg-emerald-500/20 text-emerald-400 border border-emerald-500/30'
                          }`}
                        >
                          {u.status === 'ACTIVE' ? t('staff.suspend') : t('staff.activate')}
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

      {/* Invite Staff Modal */}
      {showInviteModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setShowInviteModal(false)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleCreateUser} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('staff.create.title')}</h3>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('staff.create.name')}
                </label>
                <input
                  type="text"
                  required
                  placeholder="Shaxzod Aliyev"
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('staff.create.email')}
                </label>
                <input
                  type="email"
                  required
                  placeholder="operator@kidstoon.uz"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('staff.create.password')}
                </label>
                <input
                  type="password"
                  required
                  placeholder="••••••••••••"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('staff.create.role')}
                </label>
                <select
                  value={role}
                  onChange={(e) => setRole(e.target.value as StaffRole)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                >
                  <option value="SUPPORT">{t('staff.roleOption.SUPPORT')}</option>
                  <option value="MODERATOR">{t('staff.roleOption.MODERATOR')}</option>
                  <option value="FINANCE">{t('staff.roleOption.FINANCE')}</option>
                  <option value="SUPERADMIN">{t('staff.roleOption.SUPERADMIN')}</option>
                </select>
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setShowInviteModal(false)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="submit"
                  disabled={isSubmitting || !email || !password}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isSubmitting ? t('staff.create.submitting') : t('staff.create.submit')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Change Role Modal */}
      {editingUser && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-sm w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setEditingUser(null)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleUpdateRole} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('staff.update.title')}</h3>
              <p className="text-xs text-slate-400">
                {t('staff.update.for', { email: editingUser.email })}
              </p>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('staff.update.newRole')}
                </label>
                <select
                  value={newRole}
                  onChange={(e) => setNewRole(e.target.value as StaffRole)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                >
                  <option value="SUPPORT">{t('staff.role.SUPPORT')}</option>
                  <option value="MODERATOR">{t('staff.role.MODERATOR')}</option>
                  <option value="FINANCE">{t('staff.role.FINANCE')}</option>
                  <option value="SUPERADMIN">{t('staff.role.SUPERADMIN')}</option>
                </select>
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setEditingUser(null)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="submit"
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2 rounded-lg text-sm transition"
                >
                  {t('staff.update.submit')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
