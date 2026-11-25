import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { apiClient, setAccessToken } from '../api/client';
import { ErrorBoundary } from '../components/ErrorBoundary';

function BoomComponent(): React.ReactElement {
  throw new Error('Unexpected UI crash');
}

describe('apiClient and ErrorBoundary (user-ui)', () => {
  beforeEach(() => {
    setAccessToken('expired-token');
    vi.restoreAllMocks();
  });

  it('deduplicates concurrent 401 refresh requests into a single /auth/refresh call', async () => {
    let refreshCount = 0;
    const fetchMock = vi.fn(async (url: RequestInfo | URL) => {
      const target = String(url);
      if (target === '/api/v1/auth/refresh') {
        refreshCount += 1;
        return new Response(JSON.stringify({ token: 'fresh-access-token' }), {
          status: 200,
          headers: { 'Content-Type': 'application/json' },
        });
      }
      if (target.startsWith('/api/v1/jobs')) {
        // Check Authorization header sent
        return new Response(JSON.stringify({ ok: true }), { status: 200 });
      }
      return new Response('{}', { status: 404 });
    });

    // Force first two calls to return 401, then subsequent calls after refresh to return 200
    let jobCallCount = 0;
    fetchMock.mockImplementation(async (url: RequestInfo | URL) => {
      const target = String(url);
      if (target === '/api/v1/auth/refresh') {
        refreshCount += 1;
        await new Promise((r) => setTimeout(r, 15));
        return new Response(JSON.stringify({ token: 'fresh-token' }), { status: 200 });
      }
      jobCallCount += 1;
      if (jobCallCount <= 2) {
        return new Response(JSON.stringify({ message: 'Expired' }), { status: 401 });
      }
      return new Response(JSON.stringify({ id: 'job-1' }), { status: 200 });
    });

    vi.stubGlobal('fetch', fetchMock);

    const [r1, r2] = await Promise.all([apiClient('/jobs'), apiClient('/jobs?page=1')]);
    expect(r1).toEqual({ id: 'job-1' });
    expect(r2).toEqual({ id: 'job-1' });
    expect(refreshCount).toBe(1);
  });

  it('ErrorBoundary catches render errors and displays fallback UI', () => {
    const spy = vi.spyOn(console, 'error').mockImplementation(() => {});
    render(
      <MemoryRouter>
        <ErrorBoundary>
          <BoomComponent />
        </ErrorBoundary>
      </MemoryRouter>
    );
    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(screen.getByText(/Unexpected UI crash/i)).toBeInTheDocument();
    spy.mockRestore();
  });
});
