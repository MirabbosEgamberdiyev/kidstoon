import React from 'react';
import { useStaffAuth } from '../../context/StaffAuthContext';
import { LogOut, Shield, User, Clock } from 'lucide-react';

export const Header: React.FC = () => {
  const { staff, logout } = useStaffAuth();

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
    <header className="h-16 border-b border-slate-800 bg-slate-900/60 backdrop-blur-md px-6 flex items-center justify-between sticky top-0 z-40">
      <div className="flex items-center space-x-3">
        <span className="text-xs font-semibold uppercase tracking-wider text-slate-400 bg-slate-800/80 px-2.5 py-1 rounded">
          KidsToon Studio Operator Backoffice
        </span>
      </div>

      <div className="flex items-center space-x-5">
        <div className="hidden md:flex items-center space-x-2 text-xs text-slate-400">
          <Clock className="w-3.5 h-3.5 text-slate-500" />
          <span>UTC {new Date().toISOString().substring(11, 16)}</span>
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
                  {staff.role}
                </span>
                <span className="text-[10px] text-emerald-400 flex items-center space-x-1">
                  <span className="w-1.5 h-1.5 rounded-full bg-emerald-400 animate-pulse"></span>
                  <span>MFA ACTIVE</span>
                </span>
              </div>
            </div>

            <button
              onClick={logout}
              title="Sign out of backoffice"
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
