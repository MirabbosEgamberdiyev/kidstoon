import React, { createContext, useContext, useState, useEffect } from 'react';
import { translations, Locale } from './translations';

interface I18nContextType {
  locale: Locale;
  setLocale: (locale: Locale) => void;
  t: (key: keyof typeof translations['uz']) => string;
  /** Localized credit unit for a number, with Russian plural rules. */
  creditUnit: (n: number) => string;
}

const I18nContext = createContext<I18nContextType | undefined>(undefined);

export const I18nProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [locale, setLocaleState] = useState<Locale>(() => {
    const urlParams = new URLSearchParams(window.location.search);
    const langParam = urlParams.get('lang');
    if (langParam === 'uz' || langParam === 'ru' || langParam === 'en') {
      return langParam;
    }
    const saved = localStorage.getItem('kidstoon_locale') as Locale;
    return saved === 'ru' || saved === 'en' ? saved : 'uz';
  });

  const setLocale = (newLocale: Locale) => {
    setLocaleState(newLocale);
    localStorage.setItem('kidstoon_locale', newLocale);
    document.documentElement.lang = newLocale;
  };

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  const t = (key: keyof typeof translations['uz']): string => {
    const dict = translations[locale] || translations.uz;
    return dict[key] || translations.uz[key] || String(key);
  };

  const creditUnit = (n: number): string => {
    const abs = Math.abs(Math.trunc(n));
    if (locale === 'ru') {
      const m10 = abs % 10;
      const m100 = abs % 100;
      if (m10 === 1 && m100 !== 11) return t('unit_credit_one');
      if (m10 >= 2 && m10 <= 4 && (m100 < 12 || m100 > 14)) return t('unit_credit_few');
      return t('unit_credit_many');
    }
    return abs === 1 ? t('unit_credit_one') : t('unit_credit_many');
  };

  return (
    <I18nContext.Provider value={{ locale, setLocale, t, creditUnit }}>
      {children}
    </I18nContext.Provider>
  );
};

export const useTranslation = () => {
  const context = useContext(I18nContext);
  if (!context) {
    throw new Error('useTranslation must be used within an I18nProvider');
  }
  return context;
};
