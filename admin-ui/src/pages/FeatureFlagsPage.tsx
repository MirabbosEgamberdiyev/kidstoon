import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { ToggleLeft, ToggleRight, Sparkles, Film, Mic, Wrench } from 'lucide-react';

export const FeatureFlagsPage: React.FC = () => {
  const [flags, setFlags] = useState<Record<string, boolean>>({});
  const [isLoading, setIsLoading] = useState(true);
  const [updatingKey, setUpdatingKey] = useState<string | null>(null);

  const loadFlags = async () => {
    try {
      setIsLoading(true);
      const res = await staffApi.getFeatureFlags();
      setFlags(res || {});
    } catch (err) {
      console.error('Failed to load feature flags', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadFlags();
  }, []);

  const handleToggle = async (key: string, currentValue: boolean) => {
    setUpdatingKey(key);
    try {
      const updated = await staffApi.updateFeatureFlag(key, !currentValue);
      setFlags(updated);
    } catch (err) {
      console.error('Failed to update feature flag', err);
    } finally {
      setUpdatingKey(null);
    }
  };

  const flagDescriptions: Record<string, { title: string; desc: string; icon: React.ElementType }> = {
    ENABLE_4K_RENDER: {
      title: '4K Ultra HD Rendering Pipeline',
      desc: 'Enables Studio & Enterprise tenants to render high-resolution 3840x2160 episodes.',
      icon: Film,
    },
    BETA_VOICE_CLONING: {
      title: 'Custom Character Voice Cloning (Beta)',
      desc: 'Allows creators to upload voice audio seeds for neural vocal cloning.',
      icon: Mic,
    },
    AUTO_YOUTUBE_SHORTS: {
      title: 'Simultaneous YouTube Shorts Generation',
      desc: 'Automatically slices and reformats 16:9 scenes into 9:16 vertical Shorts.',
      icon: Sparkles,
    },
    MAINTENANCE_MODE: {
      title: 'Global Read-Only Maintenance Mode',
      desc: 'Restricts video generation and credit top-ups during scheduled database maintenance.',
      icon: Wrench,
    },
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">Dynamic Feature Flags</h1>
          <p className="text-sm text-slate-400 mt-1">
            Toggle platform capabilities, beta modules, and emergency circuit breakers at runtime without redeploying.
          </p>
        </div>
      </div>

      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm divide-y divide-slate-800/80">
        {isLoading ? (
          <div className="p-8 text-center text-slate-500 text-sm">Loading feature flags...</div>
        ) : (
          Object.entries(flags).map(([key, enabled]) => {
            const meta = flagDescriptions[key] || {
              title: key,
              desc: 'Runtime feature flag control',
              icon: ToggleLeft,
            };
            const Icon = meta.icon;

            return (
              <div
                key={key}
                className="p-6 flex items-center justify-between hover:bg-slate-850/40 transition gap-4"
              >
                <div className="flex items-start space-x-4">
                  <div className="w-10 h-10 rounded-xl bg-indigo-600/10 border border-indigo-500/20 text-indigo-400 flex items-center justify-center shrink-0 mt-0.5">
                    <Icon className="w-5 h-5" />
                  </div>
                  <div>
                    <div className="flex items-center space-x-2.5">
                      <h3 className="font-semibold text-white text-base">{meta.title}</h3>
                      <span className="font-mono text-[10px] text-slate-500 bg-slate-950 px-2 py-0.5 rounded border border-slate-800">
                        {key}
                      </span>
                    </div>
                    <p className="text-sm text-slate-400 mt-1">{meta.desc}</p>
                  </div>
                </div>

                <button
                  onClick={() => handleToggle(key, enabled)}
                  disabled={updatingKey === key}
                  className={`p-2 rounded-xl transition flex items-center space-x-2 shrink-0 ${
                    enabled
                      ? 'text-indigo-400 bg-indigo-500/10 hover:bg-indigo-500/20 border border-indigo-500/30'
                      : 'text-slate-500 bg-slate-950 hover:bg-slate-800 border border-slate-800'
                  }`}
                >
                  {enabled ? (
                    <>
                      <span className="text-xs font-bold uppercase tracking-wider text-indigo-400">Enabled</span>
                      <ToggleRight className="w-6 h-6 text-indigo-400" />
                    </>
                  ) : (
                    <>
                      <span className="text-xs font-bold uppercase tracking-wider text-slate-500">Disabled</span>
                      <ToggleLeft className="w-6 h-6 text-slate-500" />
                    </>
                  )}
                </button>
              </div>
            );
          })
        )}
      </div>
    </div>
  );
};
