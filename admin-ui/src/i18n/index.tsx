import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { translations, DEFAULT_LOCALE, LOCALES } from './translations';
import type { Locale, TranslationKey } from './translations';
import {
  formatCurrency as fmtCurrency,
  formatDate as fmtDate,
  formatDateTime as fmtDateTime,
  formatNumber as fmtNumber,
  formatTime as fmtTime,
} from './format';

export { translations };
export type { Locale, TranslationKey };
export { LOCALES };

export const LOCALE_STORAGE_KEY = 'kidstoon_locale';

export type TranslateParams = Record<string, string | number>;

export function isLocale(value: unknown): value is Locale {
  return value === 'uz' || value === 'ru' || value === 'en';
}

/** Reads the persisted locale (safe outside React, e.g. in class components). */
export function getStoredLocale(): Locale {
  try {
    const saved = localStorage.getItem(LOCALE_STORAGE_KEY);
    return isLocale(saved) ? saved : DEFAULT_LOCALE;
  } catch {
    return DEFAULT_LOCALE;
  }
}

/** Translates outside React. Supports {name} placeholders. */
export function translate(locale: Locale, key: TranslationKey, params?: TranslateParams): string {
  const dict = translations[locale] || translations[DEFAULT_LOCALE];
  const raw: string = (dict as Record<string, string>)[key] || (translations.uz as Record<string, string>)[key] || String(key);
  if (!params) return raw;
  return raw.replace(/\{(\w+)\}/g, (m, name: string) => (name in params ? String(params[name]) : m));
}

interface I18nContextType {
  locale: Locale;
  setLocale: (locale: Locale) => void;
  t: (key: TranslationKey, params?: TranslateParams) => string;
  formatDate: (value: string | number | Date | null | undefined, fallback?: string) => string;
  formatDateTime: (value: string | number | Date | null | undefined, fallback?: string) => string;
  formatTime: (value: string | number | Date | null | undefined, fallback?: string) => string;
  formatNumber: (value: number, options?: Intl.NumberFormatOptions) => string;
  formatCurrency: (value: number, currency?: string, options?: Intl.NumberFormatOptions) => string;
}

const I18nContext = createContext<I18nContextType | undefined>(undefined);

export const I18nProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [locale, setLocaleState] = useState<Locale>(getStoredLocale);

  const setLocale = useCallback((newLocale: Locale) => {
    setLocaleState(newLocale);
    try {
      localStorage.setItem(LOCALE_STORAGE_KEY, newLocale);
    } catch {
      // storage unavailable; keep in-memory locale
    }
    document.documentElement.lang = newLocale;
  }, []);

  useEffect(() => {
    document.documentElement.lang = locale;
  }, [locale]);

  const value = useMemo<I18nContextType>(
    () => ({
      locale,
      setLocale,
      t: (key, params) => translate(locale, key, params),
      formatDate: (v, fallback) => fmtDate(v, locale, fallback),
      formatDateTime: (v, fallback) => fmtDateTime(v, locale, fallback),
      formatTime: (v, fallback) => fmtTime(v, locale, fallback),
      formatNumber: (v, options) => fmtNumber(v, locale, options),
      formatCurrency: (v, currency, options) => fmtCurrency(v, locale, currency, options),
    }),
    [locale, setLocale]
  );

  return <I18nContext.Provider value={value}>{children}</I18nContext.Provider>;
};

export const useTranslation = () => {
  const context = useContext(I18nContext);
  if (!context) {
    throw new Error('useTranslation must be used within an I18nProvider');
  }
  return context;
};
