import React from 'react';
import { LegalLayout } from '../../components/LegalLayout';
import { useTranslation } from '../../i18n';

export const RefundPolicyPage: React.FC = () => {
  const { t } = useTranslation();
  return (
    <LegalLayout
      title={t('refund_title')}
      subtitle={t('refund_subtitle')}
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('refund_s1_title')}</h2>
        <p>
          {t('refund_s1_p1_pre')} <strong>{t('refund_s1_p1_bold')}</strong> {t('refund_s1_p1_post')}
        </p>
        <p className="text-xs text-slate-500">
          {t('refund_s1_p2')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('refund_s2_title')}</h2>
        <p>
          {t('refund_s2_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('refund_s3_title')}</h2>
        <p>
          {t('refund_s3_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('refund_s4_title')}</h2>
        <p>
          {t('refund_s4_p1')}
        </p>
        <p className="text-xs text-slate-500">
          {t('refund_s4_contact')}
        </p>
      </section>
    </LegalLayout>
  );
};
