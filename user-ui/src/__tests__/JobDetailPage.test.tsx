import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, waitFor, fireEvent } from '@testing-library/react';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { I18nProvider } from '../i18n';
import { JobDetailPage } from '../pages/creator/JobDetailPage';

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

class MockEventSource {
  static instances: MockEventSource[] = [];
  url: string;
  listeners: Record<string, Array<(ev: MessageEvent) => void>> = {};
  onerror: ((ev: Event) => void) | null = null;
  closed = false;

  constructor(url: string) {
    this.url = url;
    MockEventSource.instances.push(this);
  }

  addEventListener(type: string, cb: (ev: MessageEvent) => void) {
    this.listeners[type] = this.listeners[type] || [];
    this.listeners[type].push(cb);
  }

  emit(type: string, data: unknown) {
    const ev = { data: JSON.stringify(data) } as MessageEvent;
    for (const cb of this.listeners[type] || []) {
      cb(ev);
    }
  }

  close() {
    this.closed = true;
  }
}

describe('JobDetailPage', () => {
  beforeEach(() => {
    MockEventSource.instances = [];
    vi.stubGlobal('EventSource', MockEventSource);
    apiClientMock.mockReset();
  });

  function renderJobDetail(jobId = 'job-uuid-42') {
    return render(
      <MemoryRouter initialEntries={[`/app/jobs/${jobId}`]}>
        <I18nProvider>
          <Routes>
            <Route path="/app/jobs/:id" element={<JobDetailPage />} />
          </Routes>
        </I18nProvider>
      </MemoryRouter>
    );
  }

  it('fetches real job details via GET /jobs/{id}, connects EventSource with SSE ticket, and closes on unmount', async () => {
    apiClientMock.mockImplementation(async (endpoint: string) => {
      if (endpoint === '/jobs/job-uuid-42') {
        return {
          job: {
            id: 'job-uuid-42',
            topic: 'Dono Tipratikan va Yulduzchalar',
            language: 'uz',
            status: 'IMAGES_READY',
            currentStage: 'CLIPS',
            publishMode: 'REQUIRE_APPROVAL',
            requestedFormats: ['LANDSCAPE_16_9'],
            requiresScriptReview: false,
            scriptApproved: true,
          },
          scriptJson: JSON.stringify({
            narration: 'Haqiqiy hikoya matni',
            lyrics: 'Haqiqiy qoshiq matni',
            scenes: [
              { sceneIndex: 1, title: 'Birinchi sahna', visualPromptEn: 'Cute hedgehog under stars', durationSec: 5 },
            ],
          }),
          stages: [],
          assets: [],
          distributionTargets: [],
        };
      }
      if (endpoint === '/jobs/job-uuid-42/events/ticket') {
        return { ticket: 'sse-ticket-abc', jobId: 'job-uuid-42', expiresAt: new Date(Date.now() + 60000).toISOString() };
      }
      return {};
    });

    const { unmount } = renderJobDetail();

    await waitFor(() => {
      expect(screen.getByText('Dono Tipratikan va Yulduzchalar')).toBeInTheDocument();
    });
    expect(screen.queryByText(/Sehrli Ayiqcha va Yangi Yil Ertagi/i)).not.toBeInTheDocument();
    expect(screen.queryByText('35%')).not.toBeInTheDocument();

    await waitFor(() => {
      expect(MockEventSource.instances).toHaveLength(1);
    });
    expect(MockEventSource.instances[0].url).toBe('/api/v1/jobs/job-uuid-42/events?ticket=sse-ticket-abc');

    MockEventSource.instances[0].emit('job-status', {
      jobId: 'job-uuid-42',
      newStatus: 'RENDERED',
      progressPercent: 92,
    });

    await waitFor(() => {
      expect(screen.getByText('92%')).toBeInTheDocument();
    });

    unmount();
    expect(MockEventSource.instances[0].closed).toBe(true);
  });

  it('shows error banner instead of silent success when /download fails', async () => {
    apiClientMock.mockImplementation(async (endpoint: string) => {
      if (endpoint === '/jobs/job-uuid-42') {
        return {
          job: {
            id: 'job-uuid-42',
            topic: 'Test Video',
            language: 'uz',
            status: 'COMPLETED',
            currentStage: 'DISTRIBUTION',
            publishMode: 'AUTO_PUBLISH',
            requestedFormats: ['LANDSCAPE_16_9'],
          },
          scriptJson: null,
          stages: [],
          assets: [],
          distributionTargets: [],
        };
      }
      if (endpoint === '/jobs/job-uuid-42/download') {
        throw new Error('Final render video not found');
      }
      return {};
    });

    renderJobDetail();

    await waitFor(() => {
      expect(screen.getByText('Test Video')).toBeInTheDocument();
    });

    fireEvent.click(screen.getByRole('button', { name: /Yuklab olish/i }));

    await waitFor(() => {
      expect(screen.getByText(/Final render video not found/i)).toBeInTheDocument();
    });
  });
});
