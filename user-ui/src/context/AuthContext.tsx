import React, { createContext, useContext, useState, useEffect, useCallback } from 'react';
import { apiClient, setAccessToken, setRefreshToken, setActiveTenantId } from '../api/client';

export interface UserDto {
  id: string;
  email: string;
  displayName: string;
  role: string;
  locale: string;
  timezone: string;
  emailVerified: boolean;
  mfaEnabled: boolean;
  active: boolean;
}

export interface TenantDto {
  id: string;
  name: string;
  type: string;
  role: string;
  planId: string;
}

export interface LoginResponse {
  token: string;
  tokenType?: string;
  refreshToken: string;
  user: UserDto;
  activeTenant: TenantDto;
  availableTenants: TenantDto[];
  mfaRequired: boolean;
  mfaToken?: string;
}

export interface SignUpRequest {
  email: string;
  password: string;
  displayName: string;
  tenantName?: string;
  ageConfirmed18Plus: boolean;
  termsAccepted: boolean;
  marketingConsent?: boolean;
}

interface AuthContextType {
  user: UserDto | null;
  activeTenant: TenantDto | null;
  availableTenants: TenantDto[];
  isAuthenticated: boolean;
  isLoading: boolean;
  mfaPending: { mfaToken: string; email: string } | null;
  login: (email: string, password: string, rememberMe?: boolean) => Promise<{ mfaRequired: boolean }>;
  signup: (req: SignUpRequest) => Promise<void>;
  verifyMfa: (code?: string, recoveryCode?: string) => Promise<void>;
  cancelMfa: () => void;
  logout: () => Promise<void>;
  switchTenant: (tenantId: string) => void;
  refreshUser: () => Promise<void>;
}

const AuthContext = createContext<AuthContextType | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserDto | null>(null);
  const [activeTenant, setActiveTenant] = useState<TenantDto | null>(null);
  const [availableTenants, setAvailableTenants] = useState<TenantDto[]>([]);
  const [isLoading, setIsLoading] = useState<boolean>(true);
  const [mfaPending, setMfaPending] = useState<{ mfaToken: string; email: string } | null>(null);

  const handleLoginSuccess = (data: LoginResponse, persistent: boolean = true) => {
    setAccessToken(data.token);
    setRefreshToken(data.refreshToken, persistent);
    setUser(data.user);
    setActiveTenant(data.activeTenant);
    if (data.activeTenant?.id) {
      setActiveTenantId(data.activeTenant.id);
    }
    setAvailableTenants(data.availableTenants || []);
    setMfaPending(null);
  };

  const refreshUser = useCallback(async () => {
    try {
      const res = await apiClient<LoginResponse>('/auth/me');
      setUser(res.user);
      setActiveTenant(res.activeTenant);
      if (res.activeTenant?.id) {
        setActiveTenantId(res.activeTenant.id);
      }
      setAvailableTenants(res.availableTenants || []);
    } catch (err) {
      // Clear session on failure
      setAccessToken(null);
      setRefreshToken(null);
      setUser(null);
      setActiveTenant(null);
      setAvailableTenants([]);
    }
  }, []);

  // Initialize auth on mount via HttpOnly refresh cookie
  useEffect(() => {
    const initAuth = async () => {
      setRefreshToken(null);
      try {
        const refreshRes = await fetch('/api/v1/auth/refresh', {
          method: 'POST',
          credentials: 'include',
          headers: { 'Content-Type': 'application/json' },
        });

        if (refreshRes.ok) {
          const data: LoginResponse = await refreshRes.json();
          handleLoginSuccess(data, true);
        } else {
          setAccessToken(null);
        }
      } catch (err) {
        setAccessToken(null);
      } finally {
        setIsLoading(false);
      }
    };

    initAuth();
  }, []);

  const login = async (email: string, password: string, rememberMe: boolean = true): Promise<{ mfaRequired: boolean }> => {
    setIsLoading(true);
    try {
      const data = await apiClient<LoginResponse>('/auth/login', {
        method: 'POST',
        body: JSON.stringify({ email, password }),
      });

      if (data.mfaRequired && data.mfaToken) {
        setMfaPending({ mfaToken: data.mfaToken, email });
        setIsLoading(false);
        return { mfaRequired: true };
      }

      handleLoginSuccess(data, rememberMe);
      setIsLoading(false);
      return { mfaRequired: false };
    } catch (err) {
      setIsLoading(false);
      throw err;
    }
  };

  const verifyMfa = async (code?: string, recoveryCode?: string) => {
    if (!mfaPending) throw new Error('No MFA challenge active');
    setIsLoading(true);
    try {
      const data = await apiClient<LoginResponse>('/auth/mfa/verify', {
        method: 'POST',
        body: JSON.stringify({
          mfaToken: mfaPending.mfaToken,
          code,
          recoveryCode,
        }),
      });

      handleLoginSuccess(data, true);
    } finally {
      setIsLoading(false);
    }
  };

  const cancelMfa = () => {
    setMfaPending(null);
  };

  const signup = async (req: SignUpRequest) => {
    setIsLoading(true);
    try {
      const data = await apiClient<LoginResponse>('/auth/signup', {
        method: 'POST',
        body: JSON.stringify(req),
      });

      handleLoginSuccess(data, true);
    } finally {
      setIsLoading(false);
    }
  };

  const logout = async () => {
    try {
      await apiClient('/auth/logout', {
        method: 'POST',
      });
    } catch {
      // ignore
    } finally {
      setAccessToken(null);
      setRefreshToken(null);
      setActiveTenantId(null);
      setUser(null);
      setActiveTenant(null);
      setAvailableTenants([]);
      setMfaPending(null);
    }
  };

  const switchTenant = (tenantId: string) => {
    const target = availableTenants.find((t) => t.id === tenantId);
    if (target) {
      setActiveTenant(target);
      setActiveTenantId(target.id);
      // Reload user context for new tenant
      refreshUser();
    }
  };

  return (
    <AuthContext.Provider
      value={{
        user,
        activeTenant,
        availableTenants,
        isAuthenticated: !!user,
        isLoading,
        mfaPending,
        login,
        signup,
        verifyMfa,
        cancelMfa,
        logout,
        switchTenant,
        refreshUser,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export const useAuth = () => {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
};
