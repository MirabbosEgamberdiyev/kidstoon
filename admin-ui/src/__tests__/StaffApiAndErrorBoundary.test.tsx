import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { apiFetch, setAccessToken } from '../api/client';
import { ErrorBoundary } from '../components/ErrorBoundary';

function AdminCrash(): React.ReactElement {
  throw new Error('Staff module failed to render');
}

describe('admin-ui apiFetch and ErrorBoundary', () => {
  beforeEach(() => {
    setAccessToken('expired-staff-token');
    vi.restoreAllMocks();
  });

  it('deduplicates concurrent 401 responses into a single /staff/auth/refresh request', async () => {
    let refreshCount = 0;
    let dataCallCount = 0;
    const fetchMock = vi.fn(async (url: RequestInfo | URL) => {
      const target = String(url);
      if (target === '/api/v1/staff/auth/refresh') {
        refreshCount += 1;
        await new Promise((r) => setTimeout(r, 15));
        return new Response(JSON.stringify({ accessToken: 'fresh-staff-token' }), { status: 200 });
      }
      dataCallCount += 1;
      if (dataCallCount <= 2) {
        return new Response(JSON.stringify({ message: 'Expired' }), { status: 401 });
      }
      return new Response(JSON.stringify({ status: 'ok' }), { status: 200 });
    });

    vi.stubGlobal('fetch', fetchMock);

    const [a, b] = await Promise.all([apiFetch('/staff/overview'), apiFetch('/staff/providers/health')]);
    expect(a).toEqual({ status: 'ok' });
    expect(b).toEqual({ status: 'ok' });
    expect(refreshCount).toBe(1);
  });

  it('ErrorBoundary catches render crash and renders recovery message', () => {
    const spy = vi.spyOn(console, 'error').mockImplementation(() => {});
    render(
      <MemoryRouter>
        <ErrorBoundary>
          <AdminCrash />
        </ErrorBoundary>
      </MemoryRouter>
    );
    expect(screen.getByRole('alert')).toBeInTheDocument();
    expect(screen.getByText(/Staff module failed to render/i)).toBeInTheDocument();
    spy.mockRestore();
  });
});
