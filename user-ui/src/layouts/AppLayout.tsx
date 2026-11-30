import React, { useEffect, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import {
  Sparkles,
  LayoutDashboard,
  PlusCircle,
  Film,
  Calendar,
  Youtube,
  Users2,
  BarChart3,
  CreditCard,
  Settings,
  Bell,
  Sun,
  Moon,
  LogOut,
  ChevronDown,
  Building,
  Menu,
  X,
  ExternalLink,
  ShieldCheck,
  CheckCircle,
  HelpCircle,
} from 'lucide-react';
import { useAuth, TenantDto } from '../context/AuthContext';
import { useTranslation } from '../i18n';
import { apiClient } from '../api/client';

export const AppLayout: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { user, activeTenant, availableTenants, switchTenant, logout } = useAuth();
  const { t, creditUnit } = useTranslation();
  const location = useLocation();
  const navigate = useNavigate();

  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [creditBalance, setCreditBalance] = useState<number | null>(null);

  useEffect(() => {
    let cancelled = false;
    apiClient<{ balance: number }>('/billing/balance')
      .then((res) => {
        if (!cancelled) setCreditBalance(res.balance);
      })
      .catch(() => {
        if (!cancelled) setCreditBalance(null);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const balanceText = creditBalance === null ? '—' : `${creditBalance} ${creditUnit(creditBalance)}`;
  const [tenantDropdownOpen, setTenantDropdownOpen] = useState(false);
  const [userDropdownOpen, setUserDropdownOpen] = useState(false);
  const [isDark, setIsDark] = useState<boolean>(() => {
    return document.documentElement.classList.contains('dark') ||
      localStorage.getItem('kidstoon_theme') === 'dark';
  });

  const toggleTheme = () => {
    const next = !isDark;
    setIsDark(next);
    if (next) {
      document.documentElement.classList.add('dark');
      localStorage.setItem('kidstoon_theme', 'dark');
    } else {
      document.documentElement.classList.remove('dark');
      localStorage.setItem('kidstoon_theme', 'light');
    }
  };

  const navItems = [
    { path: '/app', label: t('misc_nav_dashboard'), icon: LayoutDashboard },
    { path: '/app/create', label: t('misc_nav_new_cartoon'), icon: PlusCircle, highlight: true },
    { path: '/app/videos', label: t('misc_nav_my_videos'), icon: Film },
    { path: '/app/calendar', label: t('misc_nav_calendar'), icon: Calendar },
    { path: '/app/channels', label: t('misc_nav_channels'), icon: Youtube },
    { path: '/app/characters', label: t('misc_nav_characters'), icon: Users2 },
    { path: '/app/analytics', label: t('misc_nav_analytics'), icon: BarChart3 },
    { path: '/app/billing', label: t('misc_nav_billing'), icon: CreditCard },
    { path: '/app/team', label: t('misc_nav_team'), icon: Building },
    { path: '/app/settings', label: t('misc_nav_settings'), icon: Settings },
  ];

  return (
    <div className="min-h-screen bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100 flex flex-col md:flex-row">
      {/* Mobile Header */}
      <div className="md:hidden flex items-center justify-between px-4 py-3 bg-white dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800 sticky top-0 z-40">
        <Link to="/app" className="flex items-center gap-2">
          <div className="w-8 h-8 rounded-xl bg-gradient-to-tr from-amber-400 via-pink-500 to-indigo-600 flex items-center justify-center text-white shadow-sm">
            <Sparkles className="w-4 h-4" />
          </div>
          <span className="font-extrabold text-base tracking-tight bg-gradient-to-r from-indigo-600 to-pink-600 bg-clip-text text-transparent">
            KidsToon
          </span>
        </Link>

        <div className="flex items-center gap-2">
          <Link
            to="/app/billing"
            className="px-2.5 py-1 rounded-lg bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 font-bold text-xs"
          >
            ⚡ {balanceText}
          </Link>
          <button
            onClick={() => setSidebarOpen(!sidebarOpen)}
            className="p-2 rounded-lg text-slate-600 dark:text-slate-300 hover:bg-slate-100 dark:hover:bg-slate-800"
          >
            {sidebarOpen ? <X className="w-5 h-5" /> : <Menu className="w-5 h-5" />}
          </button>
        </div>
      </div>

      {/* Sidebar Navigation */}
      <aside
        className={`fixed inset-y-0 left-0 z-50 w-64 bg-white dark:bg-slate-900 border-r border-slate-200 dark:border-slate-800 flex flex-col justify-between transition-transform duration-200 ease-in-out md:translate-x-0 md:static ${
          sidebarOpen ? 'translate-x-0' : '-translate-x-full'
        }`}
      >
        <div>
          {/* Brand header */}
          <div className="p-4 flex items-center justify-between border-b border-slate-100 dark:border-slate-800">
            <Link to="/app" className="flex items-center gap-2.5">
              <div className="w-9 h-9 rounded-2xl bg-gradient-to-tr from-amber-400 via-pink-500 to-indigo-600 flex items-center justify-center text-white shadow-md shadow-pink-500/20">
                <Sparkles className="w-5 h-5" />
              </div>
              <div className="flex flex-col">
                <span className="font-extrabold text-lg tracking-tight bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 bg-clip-text text-transparent">
                  KidsToon
                </span>
                <span className="text-[9px] uppercase font-bold tracking-widest text-slate-400 -mt-1">
                  {t('app_studio_creator')}
                </span>
              </div>
            </Link>

            <button
              onClick={() => setSidebarOpen(false)}
              className="md:hidden p-1 text-slate-400 hover:text-slate-600"
            >
              <X className="w-5 h-5" />
            </button>
          </div>

          {/* Tenant Selector Dropdown */}
          <div className="p-3 border-b border-slate-100 dark:border-slate-800">
            <div className="relative">
              <button
                onClick={() => setTenantDropdownOpen(!tenantDropdownOpen)}
                className="w-full flex items-center justify-between p-2 rounded-xl bg-slate-50 dark:bg-slate-800 hover:bg-slate-100 dark:hover:bg-slate-700/60 transition-colors text-left"
              >
                <div className="flex items-center gap-2 overflow-hidden">
                  <div className="w-7 h-7 rounded-lg bg-indigo-100 dark:bg-indigo-900/60 text-indigo-600 dark:text-indigo-400 flex items-center justify-center font-bold text-xs flex-shrink-0">
                    {activeTenant?.name ? activeTenant.name.charAt(0).toUpperCase() : 'S'}
                  </div>
                  <div className="overflow-hidden">
                    <div className="text-xs font-bold text-slate-900 dark:text-white truncate">
                      {activeTenant?.name || t('misc_default_tenant')}
                    </div>
                    <div className="text-[10px] text-slate-400 capitalize">
                      {activeTenant?.planId || 'Creator'} {t('misc_plan_suffix')}
                    </div>
                  </div>
                </div>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400 flex-shrink-0 ml-1" />
              </button>

              {tenantDropdownOpen && (
                <div className="absolute top-full left-0 right-0 mt-1 bg-white dark:bg-slate-800 rounded-xl shadow-lg border border-slate-200 dark:border-slate-700 py-1.5 z-50">
                  <div className="px-3 py-1 text-[10px] uppercase font-bold text-slate-400">
                    {t('misc_available_tenants')}
                  </div>
                  {availableTenants.map((t) => (
                    <button
                      key={t.id}
                      onClick={() => {
                        switchTenant(t.id);
                        setTenantDropdownOpen(false);
                      }}
                      className={`w-full flex items-center gap-2 px-3 py-1.5 text-xs text-left font-medium ${
                        activeTenant?.id === t.id
                          ? 'bg-indigo-50 dark:bg-indigo-900/30 text-indigo-600 dark:text-indigo-400 font-bold'
                          : 'text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700/50'
                      }`}
                    >
                      <Building className="w-3.5 h-3.5" />
                      <span className="truncate">{t.name}</span>
                    </button>
                  ))}
                  <div className="border-t border-slate-100 dark:border-slate-700 my-1 pt-1">
                    <Link
                      to="/app/team"
                      onClick={() => setTenantDropdownOpen(false)}
                      className="w-full flex items-center gap-1.5 px-3 py-1.5 text-xs text-indigo-600 dark:text-indigo-400 font-semibold hover:bg-indigo-50 dark:hover:bg-indigo-950/40"
                    >
                      <Building className="w-3.5 h-3.5" />
                      <span>{t('misc_add_workspace')}</span>
                    </Link>
                  </div>
                </div>
              )}
            </div>
          </div>

          {/* Nav links */}
          <nav className="p-3 space-y-1">
            {navItems.map((item) => {
              const Icon = item.icon;
              const isActive = location.pathname === item.path;
              return (
                <Link
                  key={item.path}
                  to={item.path}
                  onClick={() => setSidebarOpen(false)}
                  className={`flex items-center gap-3 min-h-[44px] md:min-h-0 px-3 py-2.5 rounded-xl text-xs font-bold transition-all ${
                    item.highlight
                      ? 'bg-gradient-to-r from-indigo-600 to-pink-600 text-white shadow-md shadow-indigo-500/20 hover:opacity-95 my-2'
                      : isActive
                      ? 'bg-indigo-50 dark:bg-indigo-900/40 text-indigo-600 dark:text-indigo-400'
                      : 'text-slate-600 dark:text-slate-400 hover:bg-slate-100 dark:hover:bg-slate-800 hover:text-slate-900 dark:hover:text-white'
                  }`}
                >
                  <Icon className={`w-4 h-4 ${item.highlight ? 'text-white' : ''}`} />
                  <span>{item.label}</span>
                </Link>
              );
            })}
          </nav>
        </div>

        {/* Sidebar Footer info */}
        <div className="p-3 border-t border-slate-100 dark:border-slate-800 space-y-2">
          {/* Quick Credit pack balance */}
          <div className="p-3 rounded-2xl bg-gradient-to-tr from-indigo-50 to-pink-50 dark:from-indigo-950/40 dark:to-pink-950/30 border border-indigo-100 dark:border-indigo-900/50 space-y-2">
            <div className="flex items-center justify-between text-xs font-bold text-slate-800 dark:text-slate-200">
              <span>{t('misc_balance')}</span>
              <span className="text-indigo-600 dark:text-indigo-400 font-black">
                {balanceText}
              </span>
            </div>
            <div className="w-full bg-slate-200 dark:bg-slate-800 h-1.5 rounded-full overflow-hidden">
              <div className="bg-gradient-to-r from-indigo-600 to-pink-600 h-full w-3/5" />
            </div>
            <Link
              to="/app/billing"
              className="w-full block text-center py-1 rounded-lg bg-white dark:bg-slate-800 text-[11px] font-bold text-indigo-600 dark:text-indigo-400 shadow-sm hover:bg-indigo-50"
            >
              {t('misc_top_up')}
            </Link>
          </div>

          <div className="flex items-center justify-between pt-1 px-1">
            <Link
              to="/help"
              className="text-[11px] text-slate-400 hover:text-slate-600 dark:hover:text-slate-300 flex items-center gap-1"
            >
              <HelpCircle className="w-3.5 h-3.5" />
              <span>{t('misc_help')}</span>
            </Link>
            <button
              onClick={toggleTheme}
              className="p-1.5 rounded-lg text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
            >
              {isDark ? <Sun className="w-4 h-4 text-amber-400" /> : <Moon className="w-4 h-4" />}
            </button>
          </div>
        </div>
      </aside>

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Desktop Topbar */}
        <header className="hidden md:flex items-center justify-between h-16 px-8 bg-white dark:bg-slate-900 border-b border-slate-200 dark:border-slate-800 sticky top-0 z-30">
          <div className="flex items-center gap-3">
            <span className="text-xs font-semibold text-slate-400">
              KidsToon Studio v2.0
            </span>
          </div>

          <div className="flex items-center gap-4">
            {/* Quick Create CTA */}
            <Link
              to="/app/create"
              className="flex items-center gap-1.5 px-3.5 py-1.5 rounded-xl bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white text-xs font-bold shadow-md shadow-pink-500/20 hover:opacity-95"
            >
              <PlusCircle className="w-3.5 h-3.5" />
              <span>{t('misc_nav_new_cartoon')}</span>
            </Link>

            {/* Notifications */}
            <Link
              to="/app/settings"
              className="p-2 min-w-[44px] min-h-[44px] md:min-w-0 md:min-h-0 inline-flex items-center justify-center rounded-xl text-slate-500 hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors relative"
              title={t('misc_notifications')}
            >
              <Bell className="w-4 h-4" />
              <span className="absolute top-1.5 right-1.5 w-2 h-2 rounded-full bg-pink-500 ring-2 ring-white dark:ring-slate-900" />
            </Link>

            {/* User Dropdown */}
            <div className="relative">
              <button
                onClick={() => setUserDropdownOpen(!userDropdownOpen)}
                className="flex items-center gap-2 p-1.5 min-h-[44px] md:min-h-0 rounded-xl hover:bg-slate-100 dark:hover:bg-slate-800 transition-colors"
              >
                <div className="w-7 h-7 rounded-xl bg-indigo-600 text-white flex items-center justify-center font-bold text-xs">
                  {user?.displayName ? user.displayName.charAt(0).toUpperCase() : 'U'}
                </div>
                <div className="text-left hidden lg:block">
                  <div className="text-xs font-bold text-slate-800 dark:text-slate-100">
                    {user?.displayName || t('misc_default_user')}
                  </div>
                  <div className="text-[10px] text-slate-400">
                    {user?.email || 'user@kidstoon.uz'}
                  </div>
                </div>
                <ChevronDown className="w-3.5 h-3.5 text-slate-400" />
              </button>

              {userDropdownOpen && (
                <div className="absolute right-0 mt-2 w-48 bg-white dark:bg-slate-800 rounded-2xl shadow-xl border border-slate-200 dark:border-slate-700 py-2 z-50">
                  <div className="px-4 py-2 border-b border-slate-100 dark:border-slate-700">
                    <div className="text-xs font-bold text-slate-900 dark:text-white truncate">
                      {user?.displayName}
                    </div>
                    <div className="text-[10px] text-slate-400 truncate">
                      {user?.email}
                    </div>
                  </div>

                  <Link
                    to="/app/settings"
                    onClick={() => setUserDropdownOpen(false)}
                    className="flex items-center gap-2 px-4 py-2 text-xs font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700/50"
                  >
                    <Settings className="w-4 h-4 text-slate-400" />
                    <span>{t('misc_profile_settings')}</span>
                  </Link>

                  <Link
                    to="/app/billing"
                    onClick={() => setUserDropdownOpen(false)}
                    className="flex items-center gap-2 px-4 py-2 text-xs font-medium text-slate-700 dark:text-slate-300 hover:bg-slate-50 dark:hover:bg-slate-700/50"
                  >
                    <CreditCard className="w-4 h-4 text-slate-400" />
                    <span>{t('misc_account_billing')}</span>
                  </Link>

                  <div className="border-t border-slate-100 dark:border-slate-700 my-1 pt-1">
                    <button
                      onClick={() => {
                        logout();
                        setUserDropdownOpen(false);
                      }}
                      className="w-full flex items-center gap-2 px-4 py-2 text-xs font-bold text-red-600 hover:bg-red-50 dark:hover:bg-red-950/30"
                    >
                      <LogOut className="w-4 h-4" />
                      <span>{t('logout')}</span>
                    </button>
                  </div>
                </div>
              )}
            </div>
          </div>
        </header>

        {/* Page Content */}
        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-7xl mx-auto w-full">
          {children}
        </main>
      </div>
    </div>
  );
};
