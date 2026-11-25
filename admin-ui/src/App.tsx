import React from 'react';
import { BrowserRouter, Routes, Route, Navigate } from 'react-router-dom';
import { StaffAuthProvider } from './context/StaffAuthContext';
import { Layout } from './components/layout/Layout';
import { ErrorBoundary } from './components/ErrorBoundary';

// Pages
import { LoginPage } from './pages/LoginPage';
import { OverviewPage } from './pages/OverviewPage';
import { TenantsPage } from './pages/TenantsPage';
import { UsersPage } from './pages/UsersPage';
import { JobsQueuePage } from './pages/JobsQueuePage';
import { ModerationQueuePage } from './pages/ModerationQueuePage';
import { ProvidersPage } from './pages/ProvidersPage';
import { YouTubeQuotaPage } from './pages/YouTubeQuotaPage';
import { PaymentsPage } from './pages/PaymentsPage';
import { PlansPromoPage } from './pages/PlansPromoPage';
import { ContentPagesPage } from './pages/ContentPagesPage';
import { AnnouncementsPage } from './pages/AnnouncementsPage';
import { FeatureFlagsPage } from './pages/FeatureFlagsPage';
import { AuditLogsPage } from './pages/AuditLogsPage';
import { SystemSettingsPage } from './pages/SystemSettingsPage';
import { StaffManagementPage } from './pages/StaffManagementPage';

export const App: React.FC = () => {
  return (
    <ErrorBoundary>
      <StaffAuthProvider>
        <BrowserRouter>
          <Routes>
          {/* Public login realm with 2-step TOTP MFA */}
          <Route path="/login" element={<LoginPage />} />

          {/* Authenticated Staff Backoffice */}
          <Route path="/" element={<Layout />}>
            <Route index element={<OverviewPage />} />
            <Route path="tenants" element={<TenantsPage />} />
            <Route path="users" element={<UsersPage />} />
            <Route path="jobs" element={<JobsQueuePage />} />
            <Route path="moderation" element={<ModerationQueuePage />} />
            <Route path="providers" element={<ProvidersPage />} />
            <Route path="youtube" element={<YouTubeQuotaPage />} />
            <Route path="payments" element={<PaymentsPage />} />
            <Route path="plans" element={<PlansPromoPage />} />
            <Route path="content" element={<ContentPagesPage />} />
            <Route path="announcements" element={<AnnouncementsPage />} />
            <Route path="feature-flags" element={<FeatureFlagsPage />} />
            <Route path="audit-logs" element={<AuditLogsPage />} />
            <Route path="settings" element={<SystemSettingsPage />} />
            <Route path="staff" element={<StaffManagementPage />} />
          </Route>

          {/* Fallback route */}
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </BrowserRouter>
    </StaffAuthProvider>
    </ErrorBoundary>
  );
};

export default App;
