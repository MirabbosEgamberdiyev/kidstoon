import React from 'react';
import { useStaffAuth } from '../../context/StaffAuthContext';
import { LogOut, Shield, User, Clock, Menu } from 'lucide-react';
import { useTranslation } from '../../i18n';
import type { TranslationKey } from '../../i18n';
import { LanguageSwitcher } from '../LanguageSwitcher';

interface HeaderProps {
  onMenuClick: () => void;
}

export const Header: React.FC<HeaderProps> = ({ onMenuClick }) => {
  const { staff, logout } = useStaffAuth();
  const { t, formatTime } = useTranslation();

  const getRoleBadgeColor = (role?: string) => {
    switch (role) {
      case 'SUPERADMIN':
        return 'bg-rose-500/10 text-rose-400 border-rose-500/20';
      case 'FINANCE':
        return 'bg-emerald-500/10 text-emerald-400 border-emerald-500/20';
      case 'MODERATOR':
        return 'bg-amber-500/10 text-amber-400 border-amber-500/20';
      case 'SUPPORT':
        return 'bg-sky-500/10 text-sky-400 border-sky-500/20';
      default:
        return 'bg-slate-500/10 text-slate-400 border-slate-500/20';
    }
  };

  return (
    <header className="h-16 border-b border-slate-800 bg-slate-900/60 backdrop-blur-md px-3 sm:px-6 flex items-center justify-between sticky top-0 z-30">
      <div className="flex items-center space-x-2 sm:space-x-3 min-w-0">
        <button
          type="button"
          onClick={onMenuClick}
          aria-label={t('layout.openMenu')}
          className="lg:hidden inline-flex items-center justify-center w-11 h-11 -ml-1 rounded-lg text-slate-300 hover:bg-slate-800 shrink-0"
        >
          <Menu className="w-5 h-5" />
        </button>
        <span className="hidden sm:inline text-xs font-semibold uppercase tracking-wider text-slate-400 bg-slate-800/80 px-2.5 py-1 rounded truncate">
          {t('layout.operatorBackoffice')}
        </span>
      </div>

      <div className="flex items-center space-x-3 sm:space-x-5">
        <LanguageSwitcher />
        <div className="hidden md:flex items-center space-x-2 text-xs text-slate-400">
          <Clock className="w-3.5 h-3.5 text-slate-500" />
          <span>{t('layout.clock', { time: formatTime(new Date()) })}</span>
        </div>

        {staff && (
          <div className="flex items-center space-x-3 pl-3 border-l border-slate-800">
            <div className="w-8 h-8 rounded-full bg-slate-800 border border-slate-700 flex items-center justify-center text-indigo-400">
              <User className="w-4 h-4" />
            </div>
            <div className="flex flex-col text-left">
              <span className="text-sm font-medium text-slate-200">{staff.displayName || staff.email}</span>
              <div className="flex items-center space-x-1.5 mt-0.5">
                <span
                  className={`text-[10px] font-semibold px-1.5 py-0.2 rounded border ${getRoleBadgeColor(
                    staff.role
                  )}`}
                >
                  {t(`staff.role.${staff.role}` as TranslationKey)}
                </span>
                <span className="text-[10px] text-emerald-400 flex items-center space-x-1">
                  <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse"></span>
                  <span>{t('layout.mfaActive')}</span>
                </span>
              </div>
            </div>

            <button
              onClick={logout}
              title={t('layout.signOut')}
              aria-label={t('layout.signOut')}
              className="p-2 text-slate-400 hover:text-rose-400 hover:bg-slate-800/60 rounded-lg transition ml-2"
            >
              <LogOut className="w-4 h-4" />
            </button>
          </div>
        )}
      </div>
    </header>
  );
};
