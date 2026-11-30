import React from 'react';
import { NavLink } from 'react-router-dom';
import { useStaffAuth } from '../../context/StaffAuthContext';
import {
  LayoutDashboard,
  Building2,
  Users,
  Film,
  ShieldAlert,
  Cpu,
  Video,
  CreditCard,
  Tag,
  Megaphone,
  FileText,
  ToggleLeft,
  Settings,
  ScrollText,
  UserCheck,
  ShieldCheck,
} from 'lucide-react';
import { StaffRole } from '../../types';
import { useTranslation } from '../../i18n';
import type { TranslationKey } from '../../i18n';

interface NavItem {
  name: TranslationKey;
  to: string;
  icon: React.ElementType;
  roles?: StaffRole[];
}

interface NavSection {
  title: TranslationKey;
  items: NavItem[];
}

interface SidebarProps {
  open: boolean;
  onClose: () => void;
}

export const Sidebar: React.FC<SidebarProps> = ({ open, onClose }) => {
  const { hasRole } = useStaffAuth();
  const { t } = useTranslation();

  const sections: NavSection[] = [
    {
      title: 'layout.section.main',
      items: [
        { name: 'layout.nav.overview', to: '/', icon: LayoutDashboard },
        { name: 'layout.nav.tenants', to: '/tenants', icon: Building2 },
        { name: 'layout.nav.users', to: '/users', icon: Users, roles: ['SUPERADMIN', 'SUPPORT'] },
      ],
    },
    {
      title: 'layout.section.operations',
      items: [
        { name: 'layout.nav.jobs', to: '/jobs', icon: Film, roles: ['SUPERADMIN', 'SUPPORT', 'MODERATOR'] },
        { name: 'layout.nav.moderation', to: '/moderation', icon: ShieldAlert, roles: ['SUPERADMIN', 'MODERATOR'] },
        { name: 'layout.nav.providers', to: '/providers', icon: Cpu, roles: ['SUPERADMIN'] },
        { name: 'layout.nav.youtube', to: '/youtube', icon: Video, roles: ['SUPERADMIN', 'SUPPORT'] },
      ],
    },
    {
      title: 'layout.section.billing',
      items: [
        { name: 'layout.nav.payments', to: '/payments', icon: CreditCard, roles: ['SUPERADMIN', 'FINANCE'] },
        { name: 'layout.nav.plans', to: '/plans', icon: Tag, roles: ['SUPERADMIN', 'FINANCE'] },
        { name: 'layout.nav.announcements', to: '/announcements', icon: Megaphone, roles: ['SUPERADMIN', 'SUPPORT'] },
      ],
    },
    {
      title: 'layout.section.platform',
      items: [
        { name: 'layout.nav.content', to: '/content', icon: FileText, roles: ['SUPERADMIN', 'SUPPORT'] },
        { name: 'layout.nav.featureFlags', to: '/feature-flags', icon: ToggleLeft, roles: ['SUPERADMIN'] },
        { name: 'layout.nav.settings', to: '/settings', icon: Settings, roles: ['SUPERADMIN'] },
        { name: 'layout.nav.auditLogs', to: '/audit-logs', icon: ScrollText },
        { name: 'layout.nav.staff', to: '/staff', icon: UserCheck, roles: ['SUPERADMIN'] },
      ],
    },
  ];

  return (
    <>
    {open && (
      <div
        className="fixed inset-0 z-40 bg-black/60 lg:hidden"
        onClick={onClose}
        aria-hidden="true"
      />
    )}
    <aside
      className={`fixed inset-y-0 left-0 z-50 w-64 transform transition-transform duration-200 lg:static lg:translate-x-0 lg:z-auto border-r border-slate-800 bg-slate-950 flex flex-col shrink-0 min-h-screen overflow-y-auto ${
        open ? 'translate-x-0' : '-translate-x-full'
      }`}
    >
      <div className="h-16 flex items-center px-6 border-b border-slate-800 space-x-2.5">
        <div className="w-8 h-8 rounded-lg bg-indigo-600 flex items-center justify-center text-white font-bold shadow-md shadow-indigo-600/30">
          <ShieldCheck className="w-5 h-5" />
        </div>
        <div className="flex flex-col">
          <span className="font-bold text-white text-base tracking-tight leading-tight">KidsToon</span>
          <span className="text-[10px] uppercase font-bold tracking-wider text-indigo-400">{t('layout.portal')}</span>
        </div>
      </div>

      <nav className="flex-1 overflow-y-auto px-4 py-5 space-y-6">
        {sections.map((section) => {
          const visibleItems = section.items.filter((item) => !item.roles || hasRole(item.roles));
          if (visibleItems.length === 0) return null;

          return (
            <div key={section.title}>
              <div className="px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-500 mb-2">
                {t(section.title)}
              </div>
              <div className="space-y-1">
                {visibleItems.map((item) => {
                  const Icon = item.icon;
                  return (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.to === '/'}
                      onClick={onClose}
                      className={({ isActive }) =>
                        `flex items-center space-x-3 px-3 py-2.5 min-h-[44px] lg:min-h-0 lg:py-2 rounded-lg text-sm font-medium transition ${
                          isActive
                            ? 'bg-indigo-600/15 text-indigo-400 border border-indigo-500/20 shadow-sm'
                            : 'text-slate-400 hover:text-slate-200 hover:bg-slate-900'
                        }`
                      }
                    >
                      <Icon className="w-4 h-4 shrink-0" />
                      <span>{t(item.name)}</span>
                    </NavLink>
                  );
                })}
              </div>
            </div>
          );
        })}
      </nav>

      <div className="p-4 border-t border-slate-800/80 text-[11px] text-slate-500 text-center">
        {t('layout.engineVersion')}
      </div>
    </aside>
    </>
  );
};
