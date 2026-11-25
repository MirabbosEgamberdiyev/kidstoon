import React from 'react';
import { Link } from 'react-router-dom';
import { Sparkles, ShieldCheck, Youtube, ExternalLink, Heart } from 'lucide-react';
import { useTranslation } from '../i18n';

export const Footer: React.FC = () => {
  const { t } = useTranslation();
  const currentYear = new Date().getFullYear();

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
              Bolalar uchun sun'iy intellekt asosida musiqiy, tarbiyaviy va ertaknamo multfilmlarni avtomatlashtirilgan tarzda yaratish va YouTube kanalingizga yuklash platformasi.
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
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-200">Mahsulot</h4>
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
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-200">Huquqiy & Xavfsizlik</h4>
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
                  Cookie sozlamalari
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
            <h4 className="text-xs font-bold uppercase tracking-wider text-slate-200">Yordam & Aloqa</h4>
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
            <span>YouTube API Services va Google maxfiylik shartlari</span>
          </div>
          <p>
            KidsToon Studio platformasi yaratilgan videolarni kanalingizga yuklash va boshqarish uchun YouTube API Services dan foydalanadi. Platformaga Google/YouTube hisobingizni ulash orqali siz{' '}
            <a
              href="https://www.youtube.com/t/terms"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-400 hover:underline inline-flex items-center gap-0.5"
            >
              YouTube Foydalanish Shartlariga (ToS) <ExternalLink className="w-2.5 h-2.5" />
            </a>{' '}
            va{' '}
            <a
              href="https://policies.google.com/privacy"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-400 hover:underline inline-flex items-center gap-0.5"
            >
              Google Maxfiylik Siyosatiga <ExternalLink className="w-2.5 h-2.5" />
            </a>{' '}
            rozilik bildirasiz. Siz o'z roziligingizni istalgan paytda{' '}
            <a
              href="https://myaccount.google.com/permissions"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-400 hover:underline inline-flex items-center gap-0.5"
            >
              Google Xavfsizlik Sozlamalari (Permissions) <ExternalLink className="w-2.5 h-2.5" />
            </a>{' '}
            orqali bekor qilishingiz mumkin.
          </p>
        </div>

        {/* Bottom copyright */}
        <div className="pt-6 flex flex-col sm:flex-row items-center justify-between text-xs text-slate-400 gap-4">
          <p>
            © {currentYear} KidsToon Studio LLC. {t('footer_rights')}
          </p>
          <p className="flex items-center gap-1">
            <span>Made with</span>
            <Heart className="w-3.5 h-3.5 text-pink-500 fill-pink-500" />
            <span>for creative parents and animators</span>
          </p>
        </div>
      </div>
    </footer>
  );
};
