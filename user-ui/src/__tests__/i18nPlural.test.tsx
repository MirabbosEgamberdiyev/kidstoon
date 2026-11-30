import React from 'react';
import { describe, it, expect, beforeEach } from 'vitest';
import { renderHook, act } from '@testing-library/react';
import { I18nProvider, useTranslation } from '../i18n';
import { translations } from '../i18n/translations';

const wrapper = ({ children }: { children: React.ReactNode }) => <I18nProvider>{children}</I18nProvider>;

describe('credit unit pluralization', () => {
  beforeEach(() => {
    localStorage.clear();
  });

  it('applies Russian plural rules', () => {
    localStorage.setItem('kidstoon_locale', 'ru');
    const { result } = renderHook(() => useTranslation(), { wrapper });
    const cases: Array<[number, string]> = [
      [1, 'кредит'],
      [2, 'кредита'],
      [4, 'кредита'],
      [5, 'кредитов'],
      [11, 'кредитов'],
      [12, 'кредитов'],
      [21, 'кредит'],
      [22, 'кредита'],
      [100, 'кредитов'],
      [0, 'кредитов'],
    ];
    for (const [n, expected] of cases) {
      expect(result.current.creditUnit(n)).toBe(expected);
    }
  });

  it('handles English and Uzbek', () => {
    const { result } = renderHook(() => useTranslation(), { wrapper });
    act(() => result.current.setLocale('en'));
    expect(result.current.creditUnit(1)).toBe('credit');
    expect(result.current.creditUnit(5)).toBe('credits');
    act(() => result.current.setLocale('uz'));
    expect(result.current.creditUnit(5)).toBe('kredit');
  });
});

describe('dictionary parity', () => {
  it('has identical keys in uz, ru and en with no empty values', () => {
    const uz = Object.keys(translations.uz).sort();
    expect(Object.keys(translations.ru).sort()).toEqual(uz);
    expect(Object.keys(translations.en).sort()).toEqual(uz);
    for (const locale of ['uz', 'ru', 'en'] as const) {
      const empty = Object.entries(translations[locale]).filter(([, v]) => !String(v).trim());
      // "*" style suffix keys may legitimately be short, but never empty
      expect(empty).toEqual([]);
    }
  });
});
