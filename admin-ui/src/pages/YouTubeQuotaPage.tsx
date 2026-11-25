import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { YouTubeQuotaResponse } from '../types';
import { Video, ShieldCheck, Clock, Layers, AlertCircle, ExternalLink } from 'lucide-react';

export const YouTubeQuotaPage: React.FC = () => {
  const [quota, setQuota] = useState<YouTubeQuotaResponse | null>(null);
  const [isLoading, setIsLoading] = useState(true);

  useEffect(() => {
    const loadQuota = async () => {
      try {
        setIsLoading(true);
        const res = await staffApi.getYouTubeQuota();
        setQuota(res);
      } catch (err) {
        console.error('Failed to load YouTube quota', err);
      } finally {
        setIsLoading(false);
      }
    };

    loadQuota();
  }, []);

  if (isLoading || !quota) {
    return (
      <div className="flex items-center justify-center py-24 text-slate-500">
        <div className="w-8 h-8 border-2 border-indigo-500 border-t-transparent rounded-full animate-spin"></div>
      </div>
    );
  }

  const usagePercent = Math.min(
    100,
    Math.round((quota.quotaUsedEstimate / (quota.dailyQuotaLimit || 1)) * 100)
  );

  return (
    <div className="space-y-8">
      <div>
        <h1 className="text-2xl font-bold text-white tracking-tight">YouTube API Services &amp; Quotas</h1>
        <p className="text-sm text-slate-400 mt-1">
          Monitor Google Cloud project quotas, per-tenant fair-share limits, and YouTube API Services compliance.
        </p>
      </div>

      {/* Main Quota Gauge */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center justify-between border-b border-slate-800 pb-4">
          <div className="flex items-center space-x-3">
            <div className="w-10 h-10 rounded-xl bg-red-600/10 border border-red-500/20 text-red-500 flex items-center justify-center">
              <Video className="w-5 h-5" />
            </div>
            <div>
              <h2 className="text-base font-semibold text-white">Google Cloud Project: {quota.gcpProject}</h2>
              <span className="text-xs text-slate-400">YouTube Data API v3 Production Quota</span>
            </div>
          </div>
          <span className="px-3 py-1 rounded-full text-xs font-bold bg-emerald-500/10 text-emerald-400 border border-emerald-500/20">
            {quota.quotaHealth}
          </span>
        </div>

        <div className="mt-6 space-y-6">
          <div>
            <div className="flex justify-between text-sm mb-2">
              <span className="font-semibold text-slate-300">Daily Quota Consumption</span>
              <span className="font-mono font-bold text-indigo-400">
                {quota.quotaUsedEstimate.toLocaleString()} / {quota.dailyQuotaLimit.toLocaleString()} units ({usagePercent}%)
              </span>
            </div>
            <div className="w-full bg-slate-950 h-3.5 rounded-full overflow-hidden border border-slate-800 p-0.5">
              <div
                className="bg-indigo-500 h-full rounded-full transition-all duration-500"
                style={{ width: `${usagePercent}%` }}
              ></div>
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-3 gap-4 pt-2">
            <div className="p-4 rounded-xl bg-slate-950/60 border border-slate-800">
              <span className="text-xs text-slate-400">Videos Uploaded Today</span>
              <div className="text-2xl font-bold text-white mt-1">{quota.uploadsTodayCount}</div>
              <div className="text-[11px] text-slate-500 mt-1">1,600 quota units / upload</div>
            </div>

            <div className="p-4 rounded-xl bg-slate-950/60 border border-slate-800">
              <span className="text-xs text-slate-400">Pacific Midnight Reset</span>
              <div className="text-sm font-semibold text-slate-200 mt-1">{quota.pacificResetTime}</div>
              <div className="text-[11px] text-slate-500 mt-1">Automatic quota refresh window</div>
            </div>

            <div className="p-4 rounded-xl bg-slate-950/60 border border-slate-800">
              <span className="text-xs text-slate-400">Remaining Upload Capacity</span>
              <div className="text-2xl font-bold text-emerald-400 mt-1">
                {Math.max(0, Math.floor((quota.dailyQuotaLimit - quota.quotaUsedEstimate) / 1600))} videos
              </div>
              <div className="text-[11px] text-slate-500 mt-1">Safe runway for today</div>
            </div>
          </div>
        </div>
      </div>

      {/* Multi-Tenant Fair-Share Allocation Card */}
      <div className="bg-slate-900 border border-slate-800 rounded-xl p-6">
        <div className="flex items-center space-x-2 border-b border-slate-800 pb-4">
          <Layers className="w-5 h-5 text-indigo-400" />
          <h2 className="text-base font-semibold text-white">Fair-Share Quota Guardrail Rules</h2>
        </div>

        <div className="grid grid-cols-1 md:grid-cols-3 gap-6 mt-6">
          <div className="p-4 bg-slate-950/60 border border-slate-800 rounded-xl">
            <h4 className="text-sm font-bold text-slate-200">Free Tier Limit</h4>
            <p className="text-xs text-slate-400 mt-1">
              Max <strong>1 upload / day</strong> per tenant. Watermark enforced. 1,600 quota units consumed.
            </p>
          </div>

          <div className="p-4 bg-slate-950/60 border border-slate-800 rounded-xl">
            <h4 className="text-sm font-bold text-slate-200">Creator Tier Limit</h4>
            <p className="text-xs text-slate-400 mt-1">
              Max <strong>3 uploads / day</strong> across up to 3 connected channels. 4,800 quota units ceiling.
            </p>
          </div>

          <div className="p-4 bg-slate-950/60 border border-slate-800 rounded-xl">
            <h4 className="text-sm font-bold text-slate-200">Studio &amp; Enterprise</h4>
            <p className="text-xs text-slate-400 mt-1">
              Max <strong>10 uploads / day</strong> with scheduled publishing intervals to prevent burst limits.
            </p>
          </div>
        </div>

        <div className="mt-6 p-4 rounded-xl bg-indigo-500/10 border border-indigo-500/20 text-xs text-indigo-300 flex items-start space-x-3">
          <AlertCircle className="w-5 h-5 shrink-0 text-indigo-400 mt-0.5" />
          <div className="space-y-1">
            <div className="font-semibold text-indigo-200">YouTube API Audit &amp; Policy Adherence</div>
            <div>
              KidsToon Studio strictly enforces COPPA designation (`madeForKids = true`), comments disabled, and
              direct permission revocation via Google Security settings.
            </div>
          </div>
        </div>
      </div>
    </div>
  );
};
