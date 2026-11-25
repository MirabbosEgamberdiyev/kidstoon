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

interface NavItem {
  name: string;
  to: string;
  icon: React.ElementType;
  roles?: StaffRole[];
}

interface NavSection {
  title: string;
  items: NavItem[];
}

export const Sidebar: React.FC = () => {
  const { hasRole } = useStaffAuth();

  const sections: NavSection[] = [
    {
      title: 'Main',
      items: [
        { name: 'Overview', to: '/', icon: LayoutDashboard },
        { name: 'Tenants', to: '/tenants', icon: Building2 },
        { name: 'End-Users', to: '/users', icon: Users, roles: ['SUPERADMIN', 'SUPPORT'] },
      ],
    },
    {
      title: 'Operations',
      items: [
        { name: 'Jobs & DLQ', to: '/jobs', icon: Film, roles: ['SUPERADMIN', 'SUPPORT', 'MODERATOR'] },
        { name: 'Moderation Queue', to: '/moderation', icon: ShieldAlert, roles: ['SUPERADMIN', 'MODERATOR'] },
        { name: 'AI Providers', to: '/providers', icon: Cpu, roles: ['SUPERADMIN'] },
        { name: 'YouTube Quotas', to: '/youtube', icon: Video, roles: ['SUPERADMIN', 'SUPPORT'] },
      ],
    },
    {
      title: 'Billing & Growth',
      items: [
        { name: 'Payments & Revenue', to: '/payments', icon: CreditCard, roles: ['SUPERADMIN', 'FINANCE'] },
        { name: 'Plans & Promos', to: '/plans', icon: Tag, roles: ['SUPERADMIN', 'FINANCE'] },
        { name: 'Announcements', to: '/announcements', icon: Megaphone, roles: ['SUPERADMIN', 'SUPPORT'] },
      ],
    },
    {
      title: 'Platform & Security',
      items: [
        { name: 'Content Pages', to: '/content', icon: FileText, roles: ['SUPERADMIN', 'SUPPORT'] },
        { name: 'Feature Flags', to: '/feature-flags', icon: ToggleLeft, roles: ['SUPERADMIN'] },
        { name: 'System Settings', to: '/settings', icon: Settings, roles: ['SUPERADMIN'] },
        { name: 'Audit Logs', to: '/audit-logs', icon: ScrollText },
        { name: 'Staff Management', to: '/staff', icon: UserCheck, roles: ['SUPERADMIN'] },
      ],
    },
  ];

  return (
    <aside className="w-64 border-r border-slate-800 bg-slate-950 flex flex-col shrink-0 min-h-screen">
      <div className="h-16 flex items-center px-6 border-b border-slate-800 space-x-2.5">
        <div className="w-8 h-8 rounded-lg bg-indigo-600 flex items-center justify-center text-white font-bold shadow-md shadow-indigo-600/30">
          <ShieldCheck className="w-5 h-5" />
        </div>
        <div className="flex flex-col">
          <span className="font-bold text-white text-base tracking-tight leading-tight">KidsToon</span>
          <span className="text-[10px] uppercase font-bold tracking-wider text-indigo-400">Staff Portal</span>
        </div>
      </div>

      <nav className="flex-1 overflow-y-auto px-4 py-5 space-y-6">
        {sections.map((section) => {
          const visibleItems = section.items.filter((item) => !item.roles || hasRole(item.roles));
          if (visibleItems.length === 0) return null;

          return (
            <div key={section.title}>
              <div className="px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-500 mb-2">
                {section.title}
              </div>
              <div className="space-y-1">
                {visibleItems.map((item) => {
                  const Icon = item.icon;
                  return (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.to === '/'}
                      className={({ isActive }) =>
                        `flex items-center space-x-3 px-3 py-2 rounded-lg text-sm font-medium transition ${
                          isActive
                            ? 'bg-indigo-600/15 text-indigo-400 border border-indigo-500/20 shadow-sm'
                            : 'text-slate-400 hover:text-slate-200 hover:bg-slate-900'
                        }`
                      }
                    >
                      <Icon className="w-4 h-4 shrink-0" />
                      <span>{item.name}</span>
                    </NavLink>
                  );
                })}
              </div>
            </div>
          );
        })}
      </nav>

      <div className="p-4 border-t border-slate-800/80 text-[11px] text-slate-500 text-center">
        KidsToon Engine v1.0.0-PROD
      </div>
    </aside>
  );
};
