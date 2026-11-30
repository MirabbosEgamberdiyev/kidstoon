import React from 'react';
import { Link, useLocation } from 'react-router-dom';
import { ArrowLeft, Printer, Shield, FileText, CheckCircle2 } from 'lucide-react';
import { Navbar } from './Navbar';
import { Footer } from './Footer';
import { useTranslation } from '../i18n';

interface LegalLayoutProps {
  title: string;
  subtitle: string;
  version: string;
  lastUpdated: string;
  children: React.ReactNode;
}

export const LegalLayout: React.FC<LegalLayoutProps> = ({
  title,
  subtitle,
  version,
  lastUpdated,
  children,
}) => {
  const location = useLocation();
  const { t, locale } = useTranslation();

  const dateTag = locale === 'ru' ? 'ru-RU' : locale === 'en' ? 'en-US' : 'uz-UZ';
  const parsedDate = new Date(lastUpdated);
  const formattedDate = Number.isNaN(parsedDate.getTime())
    ? lastUpdated
    : parsedDate.toLocaleDateString(dateTag, { year: 'numeric', month: 'long', day: 'numeric', timeZone: 'UTC' });

  const legalLinks = [
    { path: '/terms', label: t('terms_link') },
    { path: '/privacy', label: t('privacy_link') },
    { path: '/cookies', label: t('cookie_link') },
    { path: '/acceptable-use', label: t('legal_nav_aup') },
    { path: '/refunds', label: t('legal_nav_refund') },
  ];

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100">
      <Navbar />

      <main className="flex-1 py-12 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto w-full">
        <div className="mb-8 flex items-center justify-between">
          <Link
            to="/"
            className="inline-flex items-center gap-2 text-sm font-semibold text-slate-600 dark:text-slate-400 hover:text-indigo-600 dark:hover:text-indigo-400 transition-colors"
          >
            <ArrowLeft className="w-4 h-4" />
            <span>{t('legal_back_home')}</span>
          </Link>

          <button
            onClick={() => window.print()}
            className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg border border-slate-300 dark:border-slate-700 text-xs font-semibold hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
          >
            <Printer className="w-3.5 h-3.5" />
            <span>{t('legal_print')}</span>
          </button>
        </div>

        <div className="grid grid-cols-1 lg:grid-cols-4 gap-8">
          {/* Legal Navigation Sidebar */}
          <aside className="lg:col-span-1 space-y-4">
            <div className="bg-white dark:bg-slate-900 rounded-2xl p-4 border border-slate-200 dark:border-slate-800 shadow-sm sticky top-24">
              <div className="flex items-center gap-2 mb-3 px-2 text-xs font-bold uppercase tracking-wider text-slate-400">
                <FileText className="w-4 h-4 text-indigo-500" />
                <span>{t('legal_docs_title')}</span>
              </div>
              <nav className="space-y-1">
                {legalLinks.map((link) => (
                  <Link
                    key={link.path}
                    to={link.path}
                    className={`block px-3 py-2 rounded-xl text-xs font-medium transition-colors ${
                      location.pathname === link.path
                        ? 'bg-indigo-50 dark:bg-indigo-900/40 text-indigo-600 dark:text-indigo-400 font-semibold border-l-4 border-indigo-600'
                        : 'text-slate-600 dark:text-slate-400 hover:bg-slate-50 dark:hover:bg-slate-800'
                    }`}
                  >
                    {link.label}
                  </Link>
                ))}
              </nav>

              <div className="mt-6 pt-4 border-t border-slate-100 dark:border-slate-800">
                <div className="flex items-center gap-2 text-xs text-emerald-600 dark:text-emerald-400 font-medium">
                  <Shield className="w-4 h-4" />
                  <span>{t('legal_official')}</span>
                </div>
              </div>
            </div>
          </aside>

          {/* Main Legal Content */}
          <article className="lg:col-span-3 bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-10 border border-slate-200 dark:border-slate-800 shadow-sm">
            <header className="pb-8 mb-8 border-b border-slate-200 dark:border-slate-800">
              <div className="flex items-center gap-3 mb-3">
                <span className="px-2.5 py-0.5 rounded-full text-xs font-semibold bg-indigo-100 dark:bg-indigo-900/60 text-indigo-700 dark:text-indigo-300">
                  {t('legal_version')} {version}
                </span>
                <span className="text-xs text-slate-400">
                  {t('legal_effective_date')} {formattedDate}
                </span>
              </div>
              <h1 className="text-2xl sm:text-3xl font-extrabold tracking-tight text-slate-900 dark:text-white">
                {title}
              </h1>
              <p className="mt-2 text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {subtitle}
              </p>
            </header>

            <div className="prose prose-slate dark:prose-invert max-w-none space-y-6 text-sm leading-relaxed text-slate-700 dark:text-slate-300">
              {children}
            </div>
          </article>
        </div>
      </main>

      <Footer />
    </div>
  );
};
