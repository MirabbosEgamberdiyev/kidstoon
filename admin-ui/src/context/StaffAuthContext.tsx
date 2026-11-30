import React, { createContext, useContext, useState, useEffect } from 'react';
import {
  StaffUser,
  StaffRole,
  StaffLoginResponse,
  StaffEnrollSetupResponse,
} from '../types';
import {
  staffApi,
  getAccessToken,
  setAccessToken,
  getActiveImpersonation,
  setActiveImpersonation,
  ImpersonationState,
} from '../api/client';
import { getStoredLocale, translate } from '../i18n';

interface StaffAuthContextType {
  staff: StaffUser | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  impersonation: ImpersonationState | null;
  startImpersonation: (tenantId: string, tenantName: string, reason: string) => Promise<void>;
  stopImpersonation: () => void;
  login: (email: string, password: string) => Promise<StaffLoginResponse>;
  verifyMfa: (mfaToken: string, code: string) => Promise<void>;
  setupEnrollment: (mfaToken: string) => Promise<StaffEnrollSetupResponse>;
  completeEnrollment: (mfaToken: string, code: string, newPassword?: string) => Promise<void>;
  logout: () => Promise<void>;
  hasRole: (roles: StaffRole[]) => boolean;
}

const StaffAuthContext = createContext<StaffAuthContextType | undefined>(undefined);

export const StaffAuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [staff, setStaff] = useState<StaffUser | null>(null);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [impersonation, setImpersonationState] = useState<ImpersonationState | null>(getActiveImpersonation());

  useEffect(() => {
    // Try to restore session on mount via refresh endpoint
    const initSession = async () => {
      try {
        const res = await staffApi.refresh();
        if (res.accessToken && res.staff) {
          setAccessToken(res.accessToken);
          setStaff(res.staff);
        }
      } catch (err) {
        // No active session or token expired
        setAccessToken(null);
        setStaff(null);
      } finally {
        setIsLoading(false);
      }
    };

    initSession();
  }, []);

  const login = async (email: string, password: string): Promise<StaffLoginResponse> => {
    const res = await staffApi.login(email, password);
    if (res.step === 'AUTHENTICATED' && res.accessToken && res.staff) {
      setAccessToken(res.accessToken);
      setStaff(res.staff);
    }
    return res;
  };

  const verifyMfa = async (mfaToken: string, code: string): Promise<void> => {
    const res = await staffApi.verifyMfa(mfaToken, code);
    if (res.accessToken && res.staff) {
      setAccessToken(res.accessToken);
      setStaff(res.staff);
    } else {
      throw new Error(translate(getStoredLocale(), 'layout.auth.invalidMfa'));
    }
  };

  const setupEnrollment = async (mfaToken: string): Promise<StaffEnrollSetupResponse> => {
    return staffApi.setupEnrollment(mfaToken);
  };

  const completeEnrollment = async (mfaToken: string, code: string, newPassword?: string): Promise<void> => {
    const res = await staffApi.completeEnrollment(mfaToken, code, newPassword);
    if (res.accessToken && res.staff) {
      setAccessToken(res.accessToken);
      setStaff(res.staff);
    } else {
      throw new Error(translate(getStoredLocale(), 'layout.auth.invalidEnroll'));
    }
  };

  const logout = async () => {
    try {
      await staffApi.logout();
    } catch {
      // ignore cookie cleanup errors on client logout
    } finally {
      setAccessToken(null);
      setActiveImpersonation(null);
      setImpersonationState(null);
      setStaff(null);
      window.location.href = '/login';
    }
  };

  const startImpersonation = async (tenantId: string, tenantName: string, reason: string) => {
    const res = await staffApi.impersonateTenant(tenantId, reason);
    const impState: ImpersonationState = {
      tenantId,
      tenantName,
      reason,
      token: res.token,
    };
    setActiveImpersonation(impState);
    setImpersonationState(impState);
  };

  const stopImpersonation = () => {
    setActiveImpersonation(null);
    setImpersonationState(null);
  };

  const hasRole = (roles: StaffRole[]): boolean => {
    if (!staff) return false;
    if (staff.role === 'SUPERADMIN') return true;
    return roles.includes(staff.role);
  };

  return (
    <StaffAuthContext.Provider
      value={{
        staff,
        isAuthenticated: !!staff,
        isLoading,
        impersonation,
        startImpersonation,
        stopImpersonation,
        login,
        verifyMfa,
        setupEnrollment,
        completeEnrollment,
        logout,
        hasRole,
      }}
    >
      {children}
    </StaffAuthContext.Provider>
  );
};

export const useStaffAuth = () => {
  const context = useContext(StaffAuthContext);
  if (!context) {
    throw new Error('useStaffAuth must be used within a StaffAuthProvider');
  }
  return context;
};
