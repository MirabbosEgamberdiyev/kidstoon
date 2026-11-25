import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { SystemSettings } from '../types';
import { Settings, Save, Shield, Clock, HardDrive, CheckCircle2 } from 'lucide-react';

export const SystemSettingsPage: React.FC = () => {
  const [settings, setSettings] = useState<SystemSettings>({
    maxJobDurationMinutes: 30,
    autoCleanupDays: 14,
    rateLimitPerMinute: 60,
    defaultFreeCredits: 10,
    maintenanceMode: false,
    logRetentionDays: 90,
    allowStaffIpWhitelistOnly: false,
    allowedStaffIps: '127.0.0.1, ::1',
  });

  const [isLoading, setIsLoading] = useState(true);
  const [isSaving, setIsSaving] = useState(false);
  const [successMsg, setSuccessMsg] = useState(false);

  useEffect(() => {
    const loadSettings = async () => {
      try {
        setIsLoading(true);
        const res = await staffApi.getSystemSettings();
        if (res) setSettings(res);
      } catch (err) {
        console.error('Failed to load system settings', err);
      } finally {
        setIsLoading(false);
      }
    };

    loadSettings();
  }, []);

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setIsSaving(true);
    setSuccessMsg(false);
    try {
      await staffApi.updateSystemSettings(settings);
      setSuccessMsg(true);
      setTimeout(() => setSuccessMsg(false), 3000);
    } catch (err) {
      console.error('Failed to update system settings', err);
    } finally {
      setIsSaving(false);
    }
  };

  if (isLoading) {
    return (
      <div className="flex items-center justify-center py-24 text-slate-500">
        <div className="w-8 h-8 border-2 border-indigo-500 border-t-transparent rounded-full animate-spin"></div>
      </div>
    );
  }

  return (
    <div className="space-y-6 max-w-4xl">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">System Configuration &amp; Policies</h1>
          <p className="text-sm text-slate-400 mt-1">
            Global execution limits, storage purge thresholds, and staff operator network security.
          </p>
        </div>
      </div>

      {successMsg && (
        <div className="p-4 rounded-xl bg-emerald-500/10 border border-emerald-500/20 text-emerald-400 text-sm flex items-center space-x-2">
          <CheckCircle2 className="w-4 h-4" />
          <span>System configuration successfully updated and propagated.</span>
        </div>
      )}

      <form onSubmit={handleSubmit} className="space-y-6">
        {/* Pipeline & Job Limits */}
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6 space-y-4">
          <div className="flex items-center space-x-2 border-b border-slate-800 pb-3">
            <Clock className="w-4 h-4 text-indigo-400" />
            <h2 className="text-base font-semibold text-white">Pipeline Execution &amp; Rate Limits</h2>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                Max Pipeline Job Duration (Minutes)
              </label>
              <input
                type="number"
                min={5}
                max={120}
                required
                value={settings.maxJobDurationMinutes}
                onChange={(e) =>
                  setSettings({ ...settings, maxJobDurationMinutes: parseInt(e.target.value) || 30 })
                }
                className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
              />
              <span className="text-[11px] text-slate-500">Jobs exceeding this time fail to DLQ</span>
            </div>

            <div>
              <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                API Rate Limit (Req / Min / Tenant)
              </label>
              <input
                type="number"
                min={10}
                max={600}
                required
                value={settings.rateLimitPerMinute}
                onChange={(e) =>
                  setSettings({ ...settings, rateLimitPerMinute: parseInt(e.target.value) || 60 })
                }
                className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
              />
              <span className="text-[11px] text-slate-500">Enforced by Redis Bucket4j rate limiter</span>
            </div>
          </div>
        </div>

        {/* Storage Retention & Cleanup */}
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6 space-y-4">
          <div className="flex items-center space-x-2 border-b border-slate-800 pb-3">
            <HardDrive className="w-4 h-4 text-indigo-400" />
            <h2 className="text-base font-semibold text-white">Storage Purge &amp; Retention Thresholds</h2>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
            <div>
              <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                Intermediate Assets Retention (Days)
              </label>
              <input
                type="number"
                min={1}
                max={90}
                required
                value={settings.autoCleanupDays}
                onChange={(e) =>
                  setSettings({ ...settings, autoCleanupDays: parseInt(e.target.value) || 14 })
                }
                className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
              />
              <span className="text-[11px] text-slate-500">Raw generated images &amp; audio clips</span>
            </div>

            <div>
              <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                Audit Log Retention (Days)
              </label>
              <input
                type="number"
                min={30}
                max={365}
                required
                value={settings.logRetentionDays}
                onChange={(e) =>
                  setSettings({ ...settings, logRetentionDays: parseInt(e.target.value) || 90 })
                }
                className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
              />
              <span className="text-[11px] text-slate-500">Compliance minimum is 90 days</span>
            </div>
          </div>
        </div>

        {/* Security & Staff IP Allow-list */}
        <div className="bg-slate-900 border border-slate-800 rounded-xl p-6 space-y-4">
          <div className="flex items-center space-x-2 border-b border-slate-800 pb-3">
            <Shield className="w-4 h-4 text-indigo-400" />
            <h2 className="text-base font-semibold text-white">Staff Portal Network Boundary</h2>
          </div>

          <div className="space-y-4">
            <label className="flex items-center space-x-3 cursor-pointer">
              <input
                type="checkbox"
                checked={settings.allowStaffIpWhitelistOnly}
                onChange={(e) =>
                  setSettings({ ...settings, allowStaffIpWhitelistOnly: e.target.checked })
                }
                className="w-4 h-4 rounded text-indigo-600 bg-slate-950 border-slate-800"
              />
              <div>
                <span className="text-sm font-semibold text-white">
                  Enforce Staff Operator IP Allow-List
                </span>
                <p className="text-xs text-slate-400">
                  Reject staff logins originating outside designated corporate CIDR blocks or VPN gateways.
                </p>
              </div>
            </label>

            {settings.allowStaffIpWhitelistOnly && (
              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                  Allowed IP Addresses / Subnets (Comma-separated)
                </label>
                <input
                  type="text"
                  value={settings.allowedStaffIps}
                  onChange={(e) => setSettings({ ...settings, allowedStaffIps: e.target.value })}
                  placeholder="127.0.0.1, 192.168.1.0/24, 213.230.80.0/24"
                  className="w-full font-mono bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>
            )}
          </div>
        </div>

        <div className="flex justify-end">
          <button
            type="submit"
            disabled={isSaving}
            className="flex items-center space-x-2 px-6 py-2.5 bg-indigo-600 hover:bg-indigo-500 text-white font-semibold rounded-xl text-sm transition disabled:opacity-50 shadow-lg shadow-indigo-600/20"
          >
            <Save className="w-4 h-4" />
            <span>{isSaving ? 'Saving Settings...' : 'Save Configuration'}</span>
          </button>
        </div>
      </form>
    </div>
  );
};
