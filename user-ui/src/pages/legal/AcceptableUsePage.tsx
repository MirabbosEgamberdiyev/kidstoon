import React from 'react';
import { AlertTriangle, ShieldCheck, XCircle } from 'lucide-react';
import { LegalLayout } from '../../components/LegalLayout';
import { useTranslation } from '../../i18n';

export const AcceptableUsePage: React.FC = () => {
  const { t } = useTranslation();
  return (
    <LegalLayout
      title={t('aup_title')}
      subtitle={t('aup_subtitle')}
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <div className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-800 text-red-900 dark:text-red-200 text-xs leading-relaxed space-y-1">
        <div className="font-bold flex items-center gap-1.5">
          <AlertTriangle className="w-4 h-4 text-red-600 dark:text-red-400" />
          <span>{t('aup_notice_title')}</span>
        </div>
        <p>
          {t('aup_notice_body')}
        </p>
      </div>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('aup_s1_title')}</h2>
        <p>{t('aup_s1_intro')}</p>
        <ul className="list-disc pl-5 space-y-1.5">
          <li><strong>{t('aup_s1_l1_label')}</strong> {t('aup_s1_l1')}</li>
          <li><strong>{t('aup_s1_l2_label')}</strong> {t('aup_s1_l2')}</li>
          <li><strong>{t('aup_s1_l3_label')}</strong> {t('aup_s1_l3')}</li>
          <li><strong>{t('aup_s1_l4_label')}</strong> {t('aup_s1_l4')}</li>
          <li><strong>{t('aup_s1_l5_label')}</strong> {t('aup_s1_l5')}</li>
          <li><strong>{t('aup_s1_l6_label')}</strong> {t('aup_s1_l6')}</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('aup_s2_title')}</h2>
        <p>
          {t('aup_s2_intro')}
        </p>
        <ul className="list-disc pl-5 space-y-1">
          <li>{t('aup_s2_l1')}</li>
          <li>{t('aup_s2_l2')}</li>
          <li>{t('aup_s2_l3')}</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('aup_s3_title')}</h2>
        <p>
          {t('aup_s3_pre')} <strong>safety@kidstoon.uz</strong> {t('aup_s3_post')}
        </p>
      </section>
    </LegalLayout>
  );
};
