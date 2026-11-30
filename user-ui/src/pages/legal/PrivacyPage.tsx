import React from 'react';
import { ExternalLink, ShieldCheck, Lock, Eye, Trash2 } from 'lucide-react';
import { LegalLayout } from '../../components/LegalLayout';
import { useTranslation } from '../../i18n';

export const PrivacyPage: React.FC = () => {
  const { t } = useTranslation();
  return (
    <LegalLayout
      title={t('privacy_title')}
      subtitle={t('privacy_subtitle')}
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 text-amber-900 dark:text-amber-200 text-xs leading-relaxed space-y-1">
        <div className="font-bold flex items-center gap-1.5">
          <ShieldCheck className="w-4 h-4 text-amber-600 dark:text-amber-400" />
          <span>{t('privacy_notice_title')}</span>
        </div>
        <p>
          {t('privacy_notice_body')}
        </p>
      </div>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('privacy_s1_title')}</h2>
        <p>
          {t('privacy_s1_intro')}
        </p>
        <ul className="list-disc pl-5 space-y-1.5">
          <li><strong>{t('privacy_s1_l1_label')}</strong> {t('privacy_s1_l1')}</li>
          <li><strong>{t('privacy_s1_l2_label')}</strong> {t('privacy_s1_l2')}</li>
          <li><strong>{t('privacy_s1_l3_label')}</strong> {t('privacy_s1_l3')}</li>
          <li><strong>{t('privacy_s1_l4_label')}</strong> {t('privacy_s1_l4')}</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white flex items-center gap-2">
          <span>{t('privacy_s2_title')}</span>
        </h2>
        <p>
          {t('privacy_s2_intro_pre')} <strong>YouTube API Services</strong> {t('privacy_s2_intro_post')}
        </p>
        <div className="space-y-2 bg-slate-100 dark:bg-slate-800/60 p-4 rounded-xl border border-slate-200 dark:border-slate-700 text-xs">
          <p>
            <strong>{t('privacy_s2_1_label')}</strong> {t('privacy_s2_1_text')}
          </p>
          <ul className="list-disc pl-5 space-y-1">
            <li>{t('privacy_s2_1_l1')}</li>
            <li>{t('privacy_s2_1_l2')} (<code>https://www.googleapis.com/auth/youtube.upload</code>).</li>
          </ul>
          <p>
            <strong>{t('privacy_s2_2_label')}</strong> {t('privacy_s2_2_text')}
          </p>
          <ul className="list-disc pl-5 space-y-1">
            <li>
              <a
                href="https://www.youtube.com/t/terms"
                target="_blank"
                rel="noopener noreferrer"
                className="text-indigo-600 dark:text-indigo-400 font-semibold hover:underline inline-flex items-center gap-1"
              >
                {t('privacy_s2_2_l1')} <ExternalLink className="w-3 h-3" />
              </a>
            </li>
            <li>
              <a
                href="https://policies.google.com/privacy"
                target="_blank"
                rel="noopener noreferrer"
                className="text-indigo-600 dark:text-indigo-400 font-semibold hover:underline inline-flex items-center gap-1"
              >
                {t('privacy_s2_2_l2')} <ExternalLink className="w-3 h-3" />
              </a>
            </li>
          </ul>
          <p>
            <strong>{t('privacy_s2_3_label')}</strong> {t('privacy_s2_3_text')}
          </p>
          <p>
            <a
              href="https://myaccount.google.com/permissions"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-600 dark:text-indigo-400 font-bold hover:underline inline-flex items-center gap-1"
            >
              {t('privacy_s2_3_link')} <ExternalLink className="w-3 h-3" />
            </a>
          </p>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('privacy_s3_title')}</h2>
        <p>
          {t('privacy_s3_intro')} 
        </p>
        <ul className="list-disc pl-5 space-y-1.5">
          <li>{t('privacy_s3_l1')}</li>
          <li>{t('privacy_s3_l2')}</li>
          <li>{t('privacy_s3_l3_pre')} <code>selfDeclaredMadeForKids=true</code> {t('privacy_s3_l3_post')}</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('privacy_s4_title')}</h2>
        <p>
          {t('privacy_s4_p1')}
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">{t('privacy_s5_title')}</h2>
        <p>
          {t('privacy_s5_p1')}
        </p>
        <p>
          {t('privacy_s5_p2')}
        </p>
      </section>
    </LegalLayout>
  );
};
