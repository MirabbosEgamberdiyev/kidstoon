import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent, waitFor } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { I18nProvider } from '../i18n';
import { CreateWizardPage } from '../pages/creator/CreateWizardPage';

const mockNavigate = vi.fn();

vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual<typeof import('react-router-dom')>('react-router-dom');
  return {
    ...actual,
    useNavigate: () => mockNavigate,
  };
});

vi.mock('../context/AuthContext', () => ({
  useAuth: () => ({
    user: { id: 'u-1', email: 'creator@kidstoon.uz', displayName: 'Creator', emailVerified: true, mfaEnabled: true },
    activeTenant: { id: 't-1', name: 'Test Studio', role: 'OWNER' },
    tenants: [{ id: 't-1', name: 'Test Studio', role: 'OWNER' }],
    isAuthenticated: true,
    isLoading: false,
    logout: vi.fn(),
    switchTenant: vi.fn(),
  }),
}));

const apiClientMock = vi.fn();

vi.mock('../api/client', async () => {
  const actual = await vi.importActual<typeof import('../api/client')>('../api/client');
  return {
    ...actual,
    apiClient: (...args: unknown[]) => apiClientMock(...args),
  };
});

describe('CreateWizardPage', () => {
  beforeEach(() => {
    mockNavigate.mockReset();
    apiClientMock.mockReset();
    apiClientMock.mockImplementation(async (endpoint: string) => {
      if (endpoint.startsWith('/characters')) return [];
      if (endpoint.startsWith('/youtube/channels')) return [];
      if (endpoint.startsWith('/billing/quote')) return { totalCredits: 30 };
      return {};
    });
  });

  function renderWizard() {
    return render(
      <MemoryRouter>
        <I18nProvider>
          <CreateWizardPage />
        </I18nProvider>
      </MemoryRouter>
    );
  }

  it('surfaces backend error and never navigates to a fake job-new-* ID when POST /jobs fails', async () => {
    apiClientMock.mockImplementation(async (endpoint: string, options?: RequestInit) => {
      if (endpoint === '/jobs' && options?.method === 'POST') {
        throw new Error('Insufficient credits for tenant');
      }
      if (endpoint.startsWith('/billing/quote')) return { totalCredits: 50 };
      return [];
    });

    renderWizard();

    const promptInput = screen.getByPlaceholderText(/Kichik quvnoq ayiqcha/i);
    fireEvent.change(promptInput, { target: { value: 'Quvnoq quyoncha haqida ertak' } });

    // Advance steps 1 -> 5
    for (let i = 0; i < 4; i++) {
      fireEvent.click(screen.getByRole('button', { name: /Keyingisi/i }));
    }

    fireEvent.click(screen.getByRole('button', { name: /Multfilmni yaratishni boshlash/i }));

    await waitFor(() => {
      expect(screen.getByText(/Insufficient credits for tenant/i)).toBeInTheDocument();
    });
    expect(mockNavigate).not.toHaveBeenCalled();
  });

  it('maps UI formats and publishMode to backend enum schema and navigates to created job ID', async () => {
    let capturedBody: { topic?: string; formats?: unknown; publishMode?: unknown } = {};
    apiClientMock.mockImplementation(async (endpoint: string, options?: RequestInit) => {
      if (endpoint === '/jobs' && options?.method === 'POST') {
        capturedBody = JSON.parse(String(options.body)) as {
          topic?: string;
          formats?: unknown;
          publishMode?: unknown;
        };
        return { id: 'real-job-uuid-999' };
      }
      if (endpoint.startsWith('/billing/quote')) return { totalCredits: 40 };
      return [];
    });

    renderWizard();

    const promptInput = screen.getByPlaceholderText(/Kichik quvnoq ayiqcha/i);
    fireEvent.change(promptInput, { target: { value: 'Alifbo haqida quvnoq qoshiq' } });

    for (let i = 0; i < 4; i++) {
      fireEvent.click(screen.getByRole('button', { name: /Keyingisi/i }));
    }

    fireEvent.click(screen.getByRole('button', { name: /Multfilmni yaratishni boshlash/i }));

    await waitFor(() => {
      expect(mockNavigate).toHaveBeenCalledWith('/app/jobs/real-job-uuid-999');
    });
    expect(capturedBody.topic).toContain('Alifbo haqida quvnoq qoshiq');
    expect(capturedBody.formats).toEqual(['LANDSCAPE_16_9', 'SHORTS_9_16']);
    expect(['REQUIRE_APPROVAL', 'AUTO_PUBLISH', 'SCHEDULE']).toContain(capturedBody.publishMode);
  });
});
