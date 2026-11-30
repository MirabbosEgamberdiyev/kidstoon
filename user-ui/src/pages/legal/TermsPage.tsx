import React from 'react';
import { LegalLayout } from '../../components/LegalLayout';
import { useTranslation } from '../../i18n';

export const TermsPage: React.FC = () => {
  const { t } = useTranslation();
  return (
    <LegalLayout
      title={t('terms_title')}
      subtitle={t('terms_subtitle')}
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s1_title')}</h2>
        <p>
          {t('terms_s1_p1')}
        </p>
        <p>
          {t('terms_s1_p2')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s2_title')}</h2>
        <p>
          {t('terms_s2_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s3_title')}</h2>
        <p>
          {t('terms_s3_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s4_title')}</h2>
        <p>
          <strong>{t('terms_s4_p1_label')}</strong> {t('terms_s4_p1')}
        </p>
        <p>
          <strong>{t('terms_s4_p2_label')}</strong> {t('terms_s4_p2')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s5_title')}</h2>
        <p>
          {t('terms_s5_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s6_title')}</h2>
        <p>
          {t('terms_s6_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s7_title')}</h2>
        <p>
          {t('terms_s7_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('terms_s8_title')}</h2>
        <p>
          {t('terms_s8_p1')}
        </p>
        <p className="text-slate-500 text-xs pt-2">
          {t('terms_s8_contact')}
        </p>
      </section>
    </LegalLayout>
  );
};
