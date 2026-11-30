import React from 'react';
import { Link } from 'react-router-dom';
import { Sparkles, ShieldCheck, Youtube, ExternalLink, Heart } from 'lucide-react';
import { useTranslation } from '../i18n';

export const Footer: React.FC = () => {
  const { t } = useTranslation();
  const currentYear = new Date().getFullYear();
  // Joins sentence fragments around inline links without a stray space before punctuation.
  const sp = (s: string) => (/^[.,]/.test(s) ? '' : ' ') + s;

  return (
    <footer className="bg-slate-950 text-slate-400 pt-16 pb-12 border-t border-slate-800">
      <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-5 gap-10 pb-12 border-b border-slate-800">
          {/* Brand info */}
          <div className="lg:col-span-2 space-y-4">
            <Link to="/" className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-2xl bg-gradient-to-tr from-amber-400 via-pink-500 to-indigo-600 flex items-center justify-center text-white shadow-md shadow-pink-500/20">
                <Sparkles className="w-4 h-4" />
              </div>
              <span className="font-extrabold text-xl tracking-tight text-white">
                KidsToon <span className="text-pink-500">Studio</span>
              </span>
            </Link>
            <p className="text-sm text-slate-400 max-w-sm leading-relaxed">
              {t('misc_footer_about')}
            </p>
            <div className="flex items-center gap-3 pt-2">
              <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-emerald-950/60 border border-emerald-800/40 text-emerald-400 text-xs font-semibold">
                <ShieldCheck className="w-4 h-4" />
                <span>COPPA & Made For Kids Compliant</span>
              </div>
            </div>
          </div>

          {/* Product links */}
          <div className="space-y-3">
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-200">{t('misc_footer_product')}</h4>
            <ul className="space-y-2 text-sm">
              <li>
                <Link to="/#how-it-works" className="hover:text-white transition-colors">
                  {t('nav_how_it_works')}
                </Link>
              </li>
              <li>
                <Link to="/pricing" className="hover:text-white transition-colors">
                  {t('nav_pricing')}
                </Link>
              </li>
              <li>
                <Link to="/examples" className="hover:text-white transition-colors">
                  {t('nav_examples')}
                </Link>
              </li>
              <li>
                <Link to="/app/wizard" className="hover:text-white transition-colors">
                  {t('nav_create')}
                </Link>
              </li>
            </ul>
          </div>

          {/* Legal & Compliance */}
          <div className="space-y-3">
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-200">{t('misc_footer_legal')}</h4>
            <ul className="space-y-2 text-sm">
              <li>
                <Link to="/terms" className="hover:text-white transition-colors">
                  {t('terms_link')}
                </Link>
              </li>
              <li>
                <Link to="/privacy" className="hover:text-white transition-colors">
                  {t('privacy_link')}
                </Link>
              </li>
              <li>
                <Link to="/cookies" className="hover:text-white transition-colors">
                  {t('cookie_link')}
                </Link>
              </li>
              <li>
                <button
                  type="button"
                  onClick={() => window.dispatchEvent(new CustomEvent('kidstoon_open_cookie_settings'))}
                  className="hover:text-white transition-colors text-left"
                >
                  {t('misc_footer_cookie_settings')}
                </button>
              </li>
              <li>
                <Link to="/acceptable-use" className="hover:text-white transition-colors">
                  {t('acceptable_use_link')}
                </Link>
              </li>
              <li>
                <Link to="/refunds" className="hover:text-white transition-colors">
                  {t('refund_link')}
                </Link>
              </li>
            </ul>
          </div>

          {/* Company & Support */}
          <div className="space-y-3">
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-200">{t('misc_footer_support')}</h4>
            <ul className="space-y-2 text-sm">
              <li>
                <Link to="/help" className="hover:text-white transition-colors">
                  {t('nav_help')}
                </Link>
              </li>
              <li>
                <Link to="/contact" className="hover:text-white transition-colors">
                  {t('nav_contact')}
                </Link>
              </li>
              <li>
                <a
                  href="https://t.me/kidstoon_support"
                  target="_blank"
                  rel="noopener noreferrer"
                  className="hover:text-white transition-colors flex items-center gap-1"
                >
                  <span>Telegram Support</span>
                  <ExternalLink className="w-3 h-3" />
                </a>
              </li>
            </ul>
          </div>
        </div>

        {/* YouTube API Services Disclosure (Mandatory for Google OAuth & YouTube API verification) */}
        <div className="py-6 border-b border-slate-800 text-xs text-slate-400 space-y-2 leading-relaxed">
          <div className="flex items-center gap-2 text-slate-300 font-semibold">
            <Youtube className="w-4 h-4 text-red-500" />
            <span>{t('misc_footer_yt_title')}</span>
          </div>
          <p>
            {t('misc_footer_yt_p1')}{' '}
            <a
              href="https://www.youtube.com/t/terms"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-400 hover:underline inline-flex items-center gap-0.5"
            >
              {t('misc_footer_yt_tos')} <ExternalLink className="w-2.5 h-2.5" />
            </a>{' '}
            {t('misc_footer_yt_and')}{' '}
            <a
              href="https://policies.google.com/privacy"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-400 hover:underline inline-flex items-center gap-0.5"
            >
              {t('misc_footer_yt_privacy')} <ExternalLink className="w-2.5 h-2.5" />
            </a>
            {sp(t('misc_footer_yt_p2'))}{' '}
            <a
              href="https://myaccount.google.com/permissions"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-400 hover:underline inline-flex items-center gap-0.5"
            >
              {t('misc_footer_yt_perms')} <ExternalLink className="w-2.5 h-2.5" />
            </a>
            {sp(t('misc_footer_yt_p3'))}
          </p>
        </div>

        {/* Bottom copyright */}
        <div className="pt-6 flex flex-col sm:flex-row items-center justify-between text-xs text-slate-400 gap-4">
          <p>
            © {currentYear} KidsToon Studio LLC. {t('footer_rights')}
          </p>
          <p className="flex items-center gap-1">
            <span>{t('misc_footer_made_with')}</span>
            <Heart className="w-3.5 h-3.5 text-pink-500 fill-pink-500" />
            <span>{t('misc_footer_for')}</span>
          </p>
        </div>
      </div>
    </footer>
  );
};
