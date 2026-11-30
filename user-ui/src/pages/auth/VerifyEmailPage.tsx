import React, { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { MailCheck, CheckCircle2, ArrowRight, RefreshCw, AlertCircle } from 'lucide-react';
import { apiClient } from '../../api/client';
import { useTranslation } from '../../i18n';

export const VerifyEmailPage: React.FC = () => {
  const { t } = useTranslation();
  const [searchParams] = useSearchParams();
  const token = searchParams.get('token');
  const [resending, setResending] = useState(false);
  const [resendSuccess, setResendSuccess] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [tokenStatus, setTokenStatus] = useState<'idle' | 'checking' | 'ok' | 'fail'>(token ? 'checking' : 'idle');
  const verifiedRef = useRef(false);

  useEffect(() => {
    if (!token || verifiedRef.current) return;
    verifiedRef.current = true;
    apiClient('/auth/verify-email', { method: 'POST', body: JSON.stringify({ token }) })
      .then(() => setTokenStatus('ok'))
      .catch(() => setTokenStatus('fail'));
  }, [token]);

  const handleResend = async () => {
    setResending(true);
    setError(null);
    try {
      await apiClient('/auth/verify-email/resend', { method: 'POST' });
      setResendSuccess(true);
    } catch (err: any) {
      setError(err.message || t('verify_err'));
    } finally {
      setResending(false);
    }
  };

  return (
    <div className="min-h-screen flex items-center justify-center p-4 bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100">
      <div className="max-w-md w-full text-center">
        <div className="w-16 h-16 rounded-2xl bg-indigo-100 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 flex items-center justify-center mx-auto shadow-md mb-6">
          <MailCheck className="w-8 h-8" />
        </div>

        <div className="bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 shadow-xl shadow-slate-200/50 dark:shadow-none space-y-4">
          <h1 className="text-2xl font-black text-slate-900 dark:text-white">
            {tokenStatus === 'ok' ? t('verify_token_ok_title') : tokenStatus === 'fail' ? t('verify_token_fail_title') : t('verify_title')}
          </h1>
          <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
            {tokenStatus === 'checking' ? t('verify_token_checking') : tokenStatus === 'ok' ? t('verify_token_ok_desc') : tokenStatus === 'fail' ? t('verify_token_fail_desc') : t('verify_desc')}
          </p>

          {resendSuccess && (
            <div className="p-3 rounded-xl bg-emerald-50 dark:bg-emerald-950/40 text-emerald-700 dark:text-emerald-300 text-xs flex items-center justify-center gap-2">
              <CheckCircle2 className="w-4 h-4" />
              <span>{t('verify_resent')}</span>
            </div>
          )}

          {error && (
            <div className="p-3 rounded-xl bg-red-50 dark:bg-red-950/40 text-red-700 dark:text-red-300 text-xs flex items-center justify-center gap-2">
              <AlertCircle className="w-4 h-4" />
              <span>{error}</span>
            </div>
          )}

          <div className="pt-4 space-y-3">
            <button
              onClick={handleResend}
              disabled={resending}
              className="w-full flex items-center justify-center gap-2 py-2.5 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-bold text-slate-700 dark:text-slate-200 hover:bg-slate-50 dark:hover:bg-slate-800 transition-colors disabled:opacity-50"
            >
              <RefreshCw className={`w-3.5 h-3.5 ${resending ? 'animate-spin' : ''}`} />
              <span>{t('verify_resend')}</span>
            </button>

            <Link
              to="/app"
              className="w-full flex items-center justify-center gap-2 py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold hover:bg-indigo-700 transition-colors shadow"
            >
              <span>{t('verify_goto_app')}</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>
        </div>
      </div>
    </div>
  );
};
