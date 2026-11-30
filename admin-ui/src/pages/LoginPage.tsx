import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { useStaffAuth } from '../context/StaffAuthContext';
import { ShieldCheck, KeyRound, Mail, Lock, ArrowRight } from 'lucide-react';
import { useTranslation } from '../i18n';
import { LanguageSwitcher } from '../components/LanguageSwitcher';

export const LoginPage: React.FC = () => {
  const navigate = useNavigate();
  const { t } = useTranslation();
  const { login, verifyMfa, setupEnrollment, completeEnrollment } = useStaffAuth();

  // Step 1: Credentials, Step 2: 2FA TOTP or First-Login Enrollment
  const [step, setStep] = useState<'CREDENTIALS' | 'MFA' | 'ENROLL'>('CREDENTIALS');
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState('');
  const [mfaToken, setMfaToken] = useState('');
  const [totpCode, setTotpCode] = useState('');
  const [enrollSecret, setEnrollSecret] = useState('');
  const [enrollQrUri, setEnrollQrUri] = useState('');
  const [mustChangePassword, setMustChangePassword] = useState(false);
  const [newPassword, setNewPassword] = useState('');

  const [isLoading, setIsLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleCredentialsSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsLoading(true);

    try {
      const res = await login(email, password);
      if (res.step === 'ENROLLMENT_REQUIRED' && res.mfaToken) {
        setMfaToken(res.mfaToken);
        const setup = await setupEnrollment(res.mfaToken);
        setEnrollSecret(setup.secret);
        setEnrollQrUri(setup.qrCodeUri);
        setMustChangePassword(setup.mustChangePassword);
        setStep('ENROLL');
      } else if (res.step === 'MFA_REQUIRED' && res.mfaToken) {
        setMfaToken(res.mfaToken);
        setStep('MFA');
      } else if (res.step === 'AUTHENTICATED') {
        navigate('/');
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('login.errLoginFailed'));
    } finally {
      setIsLoading(false);
    }
  };

  const handleEnrollSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (mustChangePassword && newPassword.length < 16) {
      setError(t('login.errPasswordShort'));
      return;
    }
    setIsLoading(true);
    try {
      await completeEnrollment(mfaToken, totpCode, mustChangePassword ? newPassword : undefined);
      navigate('/');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('login.errEnrollFailed'));
    } finally {
      setIsLoading(false);
    }
  };

  const handleMfaSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setIsLoading(true);

    try {
      await verifyMfa(mfaToken, totpCode);
      navigate('/');
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('login.errInvalidCode'));
    } finally {
      setIsLoading(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-950 flex items-center justify-center p-4">
      <div className="max-w-md w-full">
        <div className="flex justify-end mb-4">
          <LanguageSwitcher />
        </div>
        <div className="text-center mb-8">
          <div className="inline-flex items-center justify-center w-12 h-12 rounded-xl bg-indigo-600/20 border border-indigo-500/30 text-indigo-400 mb-4 shadow-lg shadow-indigo-600/10">
            <ShieldCheck className="w-6 h-6" />
          </div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('login.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">{t('login.subtitle')}</p>
        </div>

        <div className="bg-slate-900 border border-slate-800 rounded-2xl p-6 sm:p-8 shadow-xl">
          {error && (
            <div className="mb-6 p-3 rounded-lg bg-rose-500/10 border border-rose-500/20 text-rose-400 text-sm">
              {error}
            </div>
          )}

          {step === 'CREDENTIALS' ? (
            <form onSubmit={handleCredentialsSubmit} className="space-y-4">
              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                  {t('login.email')}
                </label>
                <div className="relative">
                  <Mail className="w-4 h-4 text-slate-500 absolute left-3 top-3.5" />
                  <input
                    type="email"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                    placeholder="operator@kidstoon.uz"
                    className="w-full bg-slate-950 border border-slate-800 rounded-lg pl-9 pr-4 py-2.5 text-sm text-slate-100 placeholder-slate-600 focus:outline-none focus:border-indigo-500 transition"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                  {t('login.password')}
                </label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-slate-500 absolute left-3 top-3.5" />
                  <input
                    type="password"
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="••••••••••••"
                    className="w-full bg-slate-950 border border-slate-800 rounded-lg pl-9 pr-4 py-2.5 text-sm text-slate-100 placeholder-slate-600 focus:outline-none focus:border-indigo-500 transition"
                  />
                </div>
              </div>

              <button
                type="submit"
                disabled={isLoading}
                className="w-full mt-2 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2.5 rounded-lg text-sm transition flex items-center justify-center space-x-2 disabled:opacity-50"
              >
                {isLoading ? (
                  <span>{t('login.verifying')}</span>
                ) : (
                  <>
                    <span>{t('login.continue')}</span>
                    <ArrowRight className="w-4 h-4" />
                  </>
                )}
              </button>
            </form>
          ) : step === 'ENROLL' ? (
            <form onSubmit={handleEnrollSubmit} className="space-y-4">
              <div className="text-center">
                <h3 className="text-base font-semibold text-white">{t('login.enrollTitle')}</h3>
                <p className="text-xs text-slate-400 mt-1">
                  {t('login.enrollDesc')}
                </p>
              </div>

              <div className="bg-slate-950 border border-slate-800 rounded-lg p-3 text-xs space-y-1.5">
                <div className="text-slate-400">{t('login.secretLabel')}</div>
                <div className="font-mono text-indigo-400 break-all select-all">{enrollSecret}</div>
                {enrollQrUri && (
                  <div className="text-[11px] text-slate-500 break-all">URI: {enrollQrUri}</div>
                )}
              </div>

              {mustChangePassword && (
                <div>
                  <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                    {t('login.newPassword')}
                  </label>
                  <input
                    type="password"
                    required
                    minLength={16}
                    value={newPassword}
                    onChange={(e) => setNewPassword(e.target.value)}
                    placeholder={t('login.newPasswordPlaceholder')}
                    className="w-full bg-slate-950 border border-slate-800 rounded-lg px-3 py-2.5 text-sm text-slate-100 placeholder-slate-600 focus:outline-none focus:border-indigo-500 transition"
                  />
                </div>
              )}

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1.5">
                  {t('login.totpLabel')}
                </label>
                <input
                  type="text"
                  required
                  maxLength={6}
                  value={totpCode}
                  onChange={(e) => setTotpCode(e.target.value.replace(/\D/g, ''))}
                  placeholder="000000"
                  className="w-full text-center tracking-[0.5em] text-2xl font-mono bg-slate-950 border border-slate-800 rounded-lg py-3 text-indigo-400 placeholder-slate-700 focus:outline-none focus:border-indigo-500 transition"
                />
              </div>

              <div className="flex space-x-3">
                <button
                  type="button"
                  onClick={() => setStep('CREDENTIALS')}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2.5 rounded-lg text-sm font-medium transition"
                >
                  {t('common.back')}
                </button>
                <button
                  type="submit"
                  disabled={isLoading || totpCode.length < 6}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2.5 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isLoading ? t('login.completing') : t('login.completeEnrollment')}
                </button>
              </div>
            </form>
          ) : (
            <form onSubmit={handleMfaSubmit} className="space-y-5">
              <div className="text-center">
                <div className="w-10 h-10 rounded-full bg-indigo-500/10 text-indigo-400 flex items-center justify-center mx-auto mb-3">
                  <KeyRound className="w-5 h-5" />
                </div>
                <h3 className="text-base font-semibold text-white">{t('login.mfaTitle')}</h3>
                <p className="text-xs text-slate-400 mt-1">
                  {t('login.mfaDesc')}
                </p>
              </div>

              <div>
                <input
                  type="text"
                  required
                  maxLength={6}
                  value={totpCode}
                  onChange={(e) => setTotpCode(e.target.value.replace(/\D/g, ''))}
                  placeholder="000000"
                  className="w-full text-center tracking-[0.5em] text-2xl font-mono bg-slate-950 border border-slate-800 rounded-lg py-3 text-indigo-400 placeholder-slate-700 focus:outline-none focus:border-indigo-500 transition"
                />
              </div>

              <div className="flex space-x-3">
                <button
                  type="button"
                  onClick={() => setStep('CREDENTIALS')}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2.5 rounded-lg text-sm font-medium transition"
                >
                  {t('common.back')}
                </button>
                <button
                  type="submit"
                  disabled={isLoading || totpCode.length < 6}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2.5 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isLoading ? t('login.signingIn') : t('login.signIn')}
                </button>
              </div>
            </form>
          )}
        </div>

        <div className="mt-8 text-center text-xs text-slate-600">
          {t('login.footer')}
        </div>
      </div>
    </div>
  );
};
