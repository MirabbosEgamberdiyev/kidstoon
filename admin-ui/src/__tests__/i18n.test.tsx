import React from 'react';
import { describe, it, expect, beforeEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { I18nProvider, useTranslation, translations, LOCALE_STORAGE_KEY } from '../i18n';
import { LanguageSwitcher } from '../components/LanguageSwitcher';

const Probe: React.FC = () => {
  const { t, locale, formatDate } = useTranslation();
  return (
    <div>
      <span data-testid="label">{t('common.save')}</span>
      <span data-testid="locale">{locale}</span>
      <span data-testid="date">{formatDate('2026-11-26T20:30:00Z')}</span>
      <span data-testid="param">{t('common.page', { page: 2, total: 5 })}</span>
      <LanguageSwitcher />
    </div>
  );
};

describe('admin-ui i18n', () => {
  beforeEach(() => {
    localStorage.clear();
    document.documentElement.lang = '';
  });

  it('defaults to uz, switches language, persists and sets html lang', () => {
    render(
      <I18nProvider>
        <Probe />
      </I18nProvider>
    );
    expect(screen.getByTestId('locale').textContent).toBe('uz');
    expect(screen.getByTestId('label').textContent).toBe('Saqlash');
    expect(document.documentElement.lang).toBe('uz');

    fireEvent.change(screen.getByLabelText(/til/i), { target: { value: 'ru' } });
    expect(screen.getByTestId('label').textContent).toBe('Сохранить');
    expect(localStorage.getItem(LOCALE_STORAGE_KEY)).toBe('ru');
    expect(document.documentElement.lang).toBe('ru');
    expect(screen.getByTestId('param').textContent).toBe('Страница 2 из 5');
  });

  it('restores persisted locale and formats dates in Asia/Tashkent', () => {
    localStorage.setItem(LOCALE_STORAGE_KEY, 'en');
    render(
      <I18nProvider>
        <Probe />
      </I18nProvider>
    );
    expect(screen.getByTestId('label').textContent).toBe('Save');
    // 20:30Z is already 27 Nov in UTC+5
    expect(screen.getByTestId('date').textContent).toContain('27');
  });

  it('has identical non-empty keys for uz, ru and en', () => {
    const keys = (l: 'uz' | 'ru' | 'en') => Object.keys(translations[l]).sort();
    expect(keys('ru')).toEqual(keys('uz'));
    expect(keys('en')).toEqual(keys('uz'));
    for (const l of ['uz', 'ru', 'en'] as const) {
      for (const [k, v] of Object.entries(translations[l])) {
        expect(typeof v === 'string' && v.trim().length > 0, `${l}:${k}`).toBe(true);
      }
    }
  });
});
