import React from 'react';
import { Globe } from 'lucide-react';
import { useTranslation, isLocale, LOCALES } from '../i18n';
import type { Locale } from '../i18n';

const LABELS: Record<Locale, string> = {
  uz: 'O‘zbek',
  ru: 'Русский',
  en: 'English',
};

interface LanguageSwitcherProps {
  className?: string;
}

export const LanguageSwitcher: React.FC<LanguageSwitcherProps> = ({ className = '' }) => {
  const { locale, setLocale, t } = useTranslation();

  return (
    <label className={`inline-flex items-center gap-1.5 text-slate-300 ${className}`}>
      <Globe className="w-4 h-4 text-slate-400 shrink-0" aria-hidden="true" />
      <span className="sr-only">{t('common.language')}</span>
      <select
        value={locale}
        onChange={(e) => {
          if (isLocale(e.target.value)) setLocale(e.target.value);
        }}
        aria-label={t('common.language')}
        className="bg-slate-800 border border-slate-700 rounded-lg text-xs font-medium text-slate-200 px-2 py-1.5 min-h-[32px] focus:outline-none focus:ring-2 focus:ring-indigo-500 cursor-pointer"
      >
        {LOCALES.map((l) => (
          <option key={l} value={l}>
            {LABELS[l]}
          </option>
        ))}
      </select>
    </label>
  );
};
