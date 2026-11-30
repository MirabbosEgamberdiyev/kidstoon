import React from 'react';
import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom';
import { I18nProvider, useTranslation } from './i18n';
import { AuthProvider, useAuth } from './context/AuthContext';
import { CookieConsentBanner } from './components/CookieConsentBanner';
import { ErrorBoundary } from './components/ErrorBoundary';
import { Sparkles } from 'lucide-react';

// Public pages
import { LandingPage } from './pages/public/LandingPage';
import { PricingPage } from './pages/public/PricingPage';
import { ExamplesPage } from './pages/public/ExamplesPage';
import { HelpCenterPage } from './pages/public/HelpCenterPage';
import { ContactPage } from './pages/public/ContactPage';
import { NotFoundPage } from './pages/public/NotFoundPage';

// Legal pages
import { TermsPage } from './pages/legal/TermsPage';
import { PrivacyPage } from './pages/legal/PrivacyPage';
import { CookiePolicyPage } from './pages/legal/CookiePolicyPage';
import { AcceptableUsePage } from './pages/legal/AcceptableUsePage';
import { RefundPolicyPage } from './pages/legal/RefundPolicyPage';

// Auth pages
import { LoginPage } from './pages/auth/LoginPage';
import { SignupPage } from './pages/auth/SignupPage';
import { MfaChallengePage } from './pages/auth/MfaChallengePage';
import { ForgotPasswordPage } from './pages/auth/ForgotPasswordPage';
import { ResetPasswordPage } from './pages/auth/ResetPasswordPage';
import { VerifyEmailPage } from './pages/auth/VerifyEmailPage';

// Creator Studio pages
import { DashboardPage } from './pages/creator/DashboardPage';
import { CreateWizardPage } from './pages/creator/CreateWizardPage';
import { JobDetailPage } from './pages/creator/JobDetailPage';
import { VideosPage } from './pages/creator/VideosPage';
import { CalendarPage } from './pages/creator/CalendarPage';
import { ChannelsPage } from './pages/creator/ChannelsPage';
import { CharactersPage } from './pages/creator/CharactersPage';
import { BillingPage } from './pages/creator/BillingPage';
import { TeamPage } from './pages/creator/TeamPage';
import { SettingsPage } from './pages/creator/SettingsPage';
import { AnalyticsPage } from './pages/creator/AnalyticsPage';

// Protected Route Guard
export const ProtectedRoute: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const { isAuthenticated, isLoading } = useAuth();
  const { t } = useTranslation();
  const location = useLocation();

  if (isLoading) {
    return (
      <div className="min-h-screen flex items-center justify-center bg-slate-50 dark:bg-slate-950">
        <div className="text-center space-y-4">
          <div className="w-16 h-16 rounded-3xl bg-gradient-to-tr from-amber-400 via-pink-500 to-indigo-600 flex items-center justify-center text-white shadow-xl mx-auto animate-bounce">
            <Sparkles className="w-8 h-8" />
          </div>
          <p className="text-sm font-bold text-slate-500 animate-pulse">
            {t('misc_loading_app')}
          </p>
        </div>
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  return <>{children}</>;
};

export const App: React.FC = () => {
  return (
    <ErrorBoundary>
      <I18nProvider>
        <AuthProvider>
          <BrowserRouter>
            <Routes>
            {/* Public Marketing */}
            <Route path="/" element={<LandingPage />} />
            <Route path="/pricing" element={<PricingPage />} />
            <Route path="/examples" element={<ExamplesPage />} />
            <Route path="/help" element={<HelpCenterPage />} />
            <Route path="/contact" element={<ContactPage />} />

            {/* Legal */}
            <Route path="/terms" element={<TermsPage />} />
            <Route path="/privacy" element={<PrivacyPage />} />
            <Route path="/cookies" element={<CookiePolicyPage />} />
            <Route path="/acceptable-use" element={<AcceptableUsePage />} />
            <Route path="/refunds" element={<RefundPolicyPage />} />

            {/* Auth */}
            <Route path="/login" element={<LoginPage />} />
            <Route path="/signup" element={<SignupPage />} />
            <Route path="/mfa-challenge" element={<MfaChallengePage />} />
            <Route path="/forgot-password" element={<ForgotPasswordPage />} />
            <Route path="/reset-password" element={<ResetPasswordPage />} />
            <Route path="/verify-email" element={<VerifyEmailPage />} />

            {/* Creator Studio App (Protected) */}
            <Route
              path="/app"
              element={
                <ProtectedRoute>
                  <DashboardPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/create"
              element={
                <ProtectedRoute>
                  <CreateWizardPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/jobs/:id"
              element={
                <ProtectedRoute>
                  <JobDetailPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/videos"
              element={
                <ProtectedRoute>
                  <VideosPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/calendar"
              element={
                <ProtectedRoute>
                  <CalendarPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/channels"
              element={
                <ProtectedRoute>
                  <ChannelsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/characters"
              element={
                <ProtectedRoute>
                  <CharactersPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/billing"
              element={
                <ProtectedRoute>
                  <BillingPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/team"
              element={
                <ProtectedRoute>
                  <TeamPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/settings"
              element={
                <ProtectedRoute>
                  <SettingsPage />
                </ProtectedRoute>
              }
            />
            <Route
              path="/app/analytics"
              element={
                <ProtectedRoute>
                  <AnalyticsPage />
                </ProtectedRoute>
              }
            />

            {/* Legacy redirect */}
            <Route path="/dashboard" element={<Navigate to="/app" replace />} />

            {/* Catch-all 404 */}
            <Route path="*" element={<NotFoundPage />} />
          </Routes>
          <CookieConsentBanner />
        </BrowserRouter>
      </AuthProvider>
    </I18nProvider>
    </ErrorBoundary>
  );
};

export default App;
