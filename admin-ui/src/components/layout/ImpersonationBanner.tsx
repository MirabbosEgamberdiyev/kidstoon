import React from 'react';
import { useStaffAuth } from '../../context/StaffAuthContext';
import { Eye, XOctagon } from 'lucide-react';
import { useTranslation } from '../../i18n';

export const ImpersonationBanner: React.FC = () => {
  const { impersonation, stopImpersonation } = useStaffAuth();
  const { t } = useTranslation();

  if (!impersonation) return null;

  return (
    <div className="bg-amber-500 text-slate-950 px-4 py-2 text-sm font-medium flex items-center justify-between sticky top-0 z-50 shadow-md">
      <div className="flex items-center space-x-2">
        <Eye className="w-5 h-5 text-slate-900 animate-pulse" />
        <span>
          <strong>{t('layout.imp.title')}</strong> {t('layout.imp.viewing')}{' '}
          <span className="font-bold underline">{impersonation.tenantName}</span> (ID: {impersonation.tenantId.substring(0, 8)}...).
          {t('layout.imp.reason')} <em>"{impersonation.reason}"</em>
        </span>
      </div>
      <button
        onClick={stopImpersonation}
        className="flex items-center space-x-1 bg-slate-950 text-amber-400 hover:bg-slate-900 px-3 py-1 rounded text-xs font-semibold transition"
      >
        <XOctagon className="w-4 h-4" />
        <span>{t('layout.imp.exit')}</span>
      </button>
    </div>
  );
};
