import React from 'react';
import { LegalLayout } from '../../components/LegalLayout';
import { useTranslation } from '../../i18n';

export const CookiePolicyPage: React.FC = () => {
  const { t } = useTranslation();
  return (
    <LegalLayout
      title={t('cookie_title')}
      subtitle={t('cookie_subtitle')}
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('cookie_s1_title')}</h2>
        <p>
          {t('cookie_s1_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('cookie_s2_title')}</h2>
        <div className="space-y-4">
          <div className="p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/40">
            <h3 className="font-bold text-slate-900 dark:text-white">{t('cookie_s2_a_title')}</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              {t('cookie_s2_a_body')}
            </p>
          </div>

          <div className="p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/40">
            <h3 className="font-bold text-slate-900 dark:text-white">{t('cookie_s2_b_title')}</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              {t('cookie_s2_b_body')}
            </p>
          </div>

          <div className="p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/40">
            <h3 className="font-bold text-slate-900 dark:text-white">{t('cookie_s2_c_title')}</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              {t('cookie_s2_c_body')}
            </p>
          </div>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('cookie_s3_title')}</h2>
        <p>
          {t('cookie_s3_p1')}
        </p>
      </section>
    </LegalLayout>
  );
};
