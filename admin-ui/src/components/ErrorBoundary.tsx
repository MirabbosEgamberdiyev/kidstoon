import React from 'react';
import { AlertOctagon, RefreshCw } from 'lucide-react';
import { getStoredLocale, translate } from '../i18n';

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
      errorMessage: error.message || translate(getStoredLocale(), 'layout.error.default'),
    };
  }

  componentDidCatch(error: Error, info: React.ErrorInfo): void {
    console.error('Admin ErrorBoundary caught error:', error, info);
  }

  private handleReload = () => {
    this.setState({ hasError: false, errorMessage: null });
    window.location.assign('/');
  };

  render() {
    if (this.state.hasError) {
      return (
        <div role="alert" className="min-h-screen bg-slate-950 text-slate-100 flex items-center justify-center p-6">
          <div className="max-w-md w-full bg-slate-900 border border-rose-500/30 rounded-2xl p-8 text-center space-y-4">
            <div className="w-12 h-12 rounded-xl bg-rose-500/10 text-rose-400 flex items-center justify-center mx-auto">
              <AlertOctagon className="w-6 h-6" />
            </div>
            <h1 className="text-lg font-bold text-white">{translate(getStoredLocale(), 'layout.error.title')}</h1>
            <p className="text-xs text-slate-400 break-words">{this.state.errorMessage}</p>
            <button
              type="button"
              onClick={this.handleReload}
              className="inline-flex items-center gap-2 px-4 py-2 rounded-lg bg-indigo-600 hover:bg-indigo-700 text-white text-xs font-semibold"
            >
              <RefreshCw className="w-4 h-4" />
              <span>{translate(getStoredLocale(), 'layout.error.return')}</span>
            </button>
          </div>
        </div>
      );
    }

    return this.props.children;
  }
}
