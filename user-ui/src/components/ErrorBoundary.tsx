import React from 'react';
import { AlertTriangle, RefreshCw } from 'lucide-react';
import { translations } from '../i18n/translations';

// Class components cannot use hooks (and this boundary sits outside I18nProvider),
// so resolve the active locale directly from the same sources as the provider.
const resolveLocale = (): 'uz' | 'ru' | 'en' => {
  try {
    const lang = new URLSearchParams(window.location.search).get('lang');
    if (lang === 'uz' || lang === 'ru' || lang === 'en') return lang;
    const saved = localStorage.getItem('kidstoon_locale');
    return saved === 'ru' || saved === 'en' ? saved : 'uz';
  } catch {
    return 'uz';
  }
};

const tr = (key: keyof typeof translations['uz']): string =>
  translations[resolveLocale()][key] || translations.uz[key];

interface ErrorBoundaryState {
  hasError: boolean;
  errorMessage: string | null;
}

export class ErrorBoundary extends React.Component<{ children: React.ReactNode }, ErrorBoundaryState> {
  constructor(props: { children: React.ReactNode }) {
    super(props);
    this.state = { hasError: false, errorMessage: null };
  }

  static getDerivedStateFromError(error: Error): ErrorBoundaryState {
    return {
      hasError: true,
      errorMessage: error.message || tr('errb_unexpected'),
    };
  }

  componentDidCatch(error: Error, info: React.ErrorInfo): void {
    console.error('UI ErrorBoundary caught an error:', error, info);
  }

  private handleReset = () => {
    this.setState({ hasError: false, errorMessage: null });
    window.location.assign('/app');
  };

  render() {
    if (this.state.hasError) {
      return (
        <div
          role="alert"
          className="min-h-screen flex items-center justify-center p-6 bg-slate-50 dark:bg-slate-950 text-slate-900 dark:text-slate-100"
        >
          <div className="max-w-md w-full bg-white dark:bg-slate-900 border border-red-200 dark:border-red-900 rounded-3xl p-8 shadow-xl space-y-4 text-center">
            <div className="w-12 h-12 rounded-2xl bg-red-100 dark:bg-red-950 text-red-600 dark:text-red-400 flex items-center justify-center mx-auto">
              <AlertTriangle className="w-6 h-6" />
            </div>
            <h1 className="text-xl font-black">{tr('errb_title')}</h1>
            <p className="text-xs text-slate-600 dark:text-slate-400 break-words">
              {this.state.errorMessage}
            </p>
            <button
              type="button"
              onClick={this.handleReset}
              className="inline-flex items-center justify-center gap-2 px-5 py-2.5 rounded-xl bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-bold transition-colors"
            >
              <RefreshCw className="w-4 h-4" />
              <span>{tr('errb_back_home')}</span>
            </button>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
