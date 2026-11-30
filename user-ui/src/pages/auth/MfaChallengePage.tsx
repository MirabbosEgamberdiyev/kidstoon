import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ShieldCheck, KeyRound, ArrowRight, ArrowLeft, AlertCircle } from 'lucide-react';
import { useAuth } from '../../context/AuthContext';
import { ApiError } from '../../api/client';
import { useTranslation } from '../../i18n';

export const MfaChallengePage: React.FC = () => {
  const { t } = useTranslation();
  const { mfaPending, verifyMfa, cancelMfa } = useAuth();
  const navigate = useNavigate();

  const [code, setCode] = useState('');
  const [recoveryCode, setRecoveryCode] = useState('');
  const [useRecovery, setUseRecovery] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  // If user navigated directly here without pending MFA, send to login
  if (!mfaPending) {
    navigate('/login', { replace: true });
    return null;
  }

  const handleVerify = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setLoading(true);

    try {
      if (useRecovery) {
        await verifyMfa(undefined, recoveryCode.trim());
      } else {
        await verifyMfa(code.trim(), undefined);
      }
      navigate('/app', { replace: true });
    } catch (err: any) {
      if (err instanceof ApiError) {
        setError(err.message || t('mfa_err_code'));
      } else {
        setError(t('mfa_err_generic'));
      }
    } finally {
      setLoading(false);
    }
  };

  const handleCancel = () => {
    cancelMfa();
    navigate('/login', { replace: true });
  };

  return (
    <div className="min-h-screen flex items-center justify-center p-4 bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100">
      <div className="max-w-md w-full">
        <div className="text-center mb-8">
          <div className="w-14 h-14 rounded-2xl bg-indigo-100 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 flex items-center justify-center mx-auto shadow-md mb-4">
            <ShieldCheck className="w-8 h-8" />
          </div>
          <h1 className="text-2xl font-black text-slate-900 dark:text-white">
            Ikki bosqichli himoya (2FA)
          </h1>
          <p className="mt-1 text-xs text-slate-500">
            Hisobingiz <strong>{mfaPending.email}</strong> xavfsizligi uchun autentifikatsiya kodini kiriting
          </p>
        </div>

        <div className="bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 shadow-xl shadow-slate-200/50 dark:shadow-none">
          {error && (
            <div className="mb-6 p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-800 flex items-start gap-3 text-red-700 dark:text-red-300 text-xs">
              <AlertCircle className="w-4 h-4 flex-shrink-0 mt-0.5" />
              <span>{error}</span>
            </div>
          )}

          <form onSubmit={handleVerify} className="space-y-5">
            {!useRecovery ? (
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-2">
                  Authenticator (Google / Apple / Microsoft) 6 xonali kodi
                </label>
                <input
                  type="text"
                  maxLength={6}
                  required
                  autoFocus
                  value={code}
                  onChange={(e) => setCode(e.target.value.replace(/\D/g, ''))}
                  placeholder="123456"
                  className="w-full text-center tracking-[0.5em] text-2xl font-black py-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 focus:outline-none focus:ring-2 focus:ring-indigo-500"
                />
              </div>
            ) : (
              <div>
                <label className="block text-xs font-bold text-slate-700 dark:text-slate-300 mb-2">
                  Zaxira tiklash kodi (Recovery Code)
                </label>
                <div className="relative">
                  <KeyRound className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    required
                    autoFocus
                    value={recoveryCode}
                    onChange={(e) => setRecoveryCode(e.target.value)}
                    placeholder="XXXXX-XXXXX"
                    className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-sm font-mono focus:outline-none focus:ring-2 focus:ring-indigo-500"
                  />
                </div>
              </div>
            )}

            <button
              type="submit"
              disabled={loading || (!useRecovery && code.length < 6) || (useRecovery && !recoveryCode.trim())}
              className="w-full py-3 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white font-bold text-sm shadow transition-colors disabled:opacity-50 flex items-center justify-center gap-2"
            >
              {loading ? (
                <span>{t('mfa_loading')}</span>
              ) : (
                <>
                  <span>{t('mfa_submit')}</span>
                  <ArrowRight className="w-4 h-4" />
                </>
              )}
            </button>
          </form>

          <div className="mt-6 pt-6 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between text-xs">
            <button
              type="button"
              onClick={() => {
                setUseRecovery(!useRecovery);
                setError(null);
              }}
              className="font-semibold text-indigo-600 dark:text-indigo-400 hover:underline"
            >
              {useRecovery ? t('mfa_use_authenticator') : t('mfa_use_recovery')}
            </button>

            <button
              type="button"
              onClick={handleCancel}
              className="flex items-center gap-1 text-slate-500 hover:text-slate-700 dark:hover:text-slate-300"
            >
              <ArrowLeft className="w-3.5 h-3.5" />
              <span>{t('mfa_cancel')}</span>
            </button>
          </div>
        </div>
      </div>
    </div>
  );
};
