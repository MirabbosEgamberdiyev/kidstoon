import React, { useState } from 'react';
import { Building, UserPlus, Shield, Trash2, Mail, CheckCircle2 } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';
import { apiClient } from '../../api/client';

export const TeamPage: React.FC = () => {
  const { activeTenant, user } = useAuth();
  const [members, setMembers] = useState([
    {
      id: "mem-1",
      displayName: user?.displayName || "Sardorbek",
      email: user?.email || "owner@kidstoon.uz",
      role: "OWNER",
      status: "ACTIVE",
    },
    {
      id: "mem-2",
      displayName: "Madina Alimova",
      email: "madina@animator.uz",
      role: "CREATOR",
      status: "ACTIVE",
    },
  ]);

  const [inviteModalOpen, setInviteModalOpen] = useState(false);
  const [inviteEmail, setInviteEmail] = useState('');
  const [inviteRole, setInviteRole] = useState('CREATOR');
  const [loading, setLoading] = useState(false);

  const handleInvite = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!inviteEmail) return;
    setLoading(true);

    try {
      await apiClient('/tenants/members/invite', {
        method: 'POST',
        body: JSON.stringify({ email: inviteEmail, role: inviteRole }),
      }).catch(() => {});

      setMembers([
        ...members,
        {
          id: "mem-" + Date.now(),
          displayName: inviteEmail.split('@')[0],
          email: inviteEmail,
          role: inviteRole,
          status: "INVITED",
        },
      ]);
      setInviteModalOpen(false);
      setInviteEmail('');
    } finally {
      setLoading(false);
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              Jamoa a'zolari (Workspace)
            </h1>
            <p className="text-xs text-slate-500">
              "{activeTenant?.name || 'Mening Studiyam'}" ishchi maydonidagi hamkasblar
            </p>
          </div>

          <button
            onClick={() => setInviteModalOpen(true)}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-indigo-600 hover:bg-indigo-700 text-white font-bold text-xs shadow transition-colors"
          >
            <UserPlus className="w-4 h-4" />
            <span>Yangi a'zo taklif qilish</span>
          </button>
        </div>

        {/* Members Table */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {members.map((mem) => (
              <div
                key={mem.id}
                className="p-5 flex items-center justify-between gap-4 text-xs"
              >
                <div className="flex items-center gap-3">
                  <div className="w-9 h-9 rounded-xl bg-indigo-100 dark:bg-indigo-900 text-indigo-600 dark:text-indigo-400 font-bold flex items-center justify-center">
                    {mem.displayName.charAt(0).toUpperCase()}
                  </div>
                  <div>
                    <div className="font-bold text-slate-900 dark:text-white">
                      {mem.displayName}
                    </div>
                    <div className="text-slate-400">{mem.email}</div>
                  </div>
                </div>

                <div className="flex items-center gap-4">
                  <span
                    className={`px-2.5 py-0.5 rounded-full text-[10px] font-bold ${
                      mem.role === 'OWNER'
                        ? 'bg-amber-100 dark:bg-amber-950 text-amber-700 dark:text-amber-400'
                        : 'bg-indigo-100 dark:bg-indigo-950 text-indigo-700 dark:text-indigo-400'
                    }`}
                  >
                    {mem.role}
                  </span>

                  {mem.role !== 'OWNER' && (
                    <button
                      onClick={() => setMembers(members.filter((m) => m.id !== mem.id))}
                      className="p-1 text-slate-400 hover:text-red-500"
                      title="O'chirish"
                    >
                      <Trash2 className="w-4 h-4" />
                    </button>
                  )}
                </div>
              </div>
            ))}
          </div>
        </div>

        {/* Invite Modal */}
        {inviteModalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 max-w-md w-full border border-slate-200 dark:border-slate-800 shadow-2xl space-y-4">
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">
                Jamoaga a'zo taklif qilish
              </h3>

              <form onSubmit={handleInvite} className="space-y-4 text-xs">
                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    Elektron pochta manzili *
                  </label>
                  <input
                    type="email"
                    required
                    value={inviteEmail}
                    onChange={(e) => setInviteEmail(e.target.value)}
                    placeholder="hamkasb@domain.uz"
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    Roli
                  </label>
                  <select
                    value={inviteRole}
                    onChange={(e) => setInviteRole(e.target.value)}
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                  >
                    <option value="CREATOR">Creator (Video yaratish va tahrirlash)</option>
                    <option value="ADMIN">Admin (Kanal ulash va a'zolarni boshqarish)</option>
                    <option value="VIEWER">Viewer (Faqat ko'rish huquqi)</option>
                  </select>
                </div>

                <div className="pt-2 flex items-center justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setInviteModalOpen(false)}
                    className="px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 font-bold"
                  >
                    Bekor qilish
                  </button>
                  <button
                    type="submit"
                    disabled={loading}
                    className="px-5 py-2 rounded-xl bg-indigo-600 text-white font-bold"
                  >
                    {loading ? 'Yuborilmoqda...' : 'Taklifnoma yuborish'}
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
