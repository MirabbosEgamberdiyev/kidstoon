import React from 'react';
import { describe, it, expect, vi, beforeEach } from 'vitest';
import { render, screen, fireEvent } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { I18nProvider } from '../i18n';
import { Sidebar } from '../components/layout/Sidebar';

vi.mock('../context/StaffAuthContext', () => ({
  useStaffAuth: () => ({ hasRole: () => true, staff: { role: 'SUPERADMIN' } }),
}));

const renderSidebar = (open: boolean, onClose = vi.fn()) =>
  render(
    <I18nProvider>
      <MemoryRouter>
        <Sidebar open={open} onClose={onClose} />
      </MemoryRouter>
    </I18nProvider>
  );

describe('Sidebar mobile drawer', () => {
  beforeEach(() => localStorage.clear());

  it('is translated off-canvas when closed and on-canvas when open', () => {
    const { container, rerender } = renderSidebar(false);
    expect(container.querySelector('aside')!.className).toContain('-translate-x-full');
    expect(container.querySelector('div[aria-hidden="true"]')).toBeNull();
    rerender(
      <I18nProvider>
        <MemoryRouter>
          <Sidebar open onClose={() => undefined} />
        </MemoryRouter>
      </I18nProvider>
    );
    expect(container.querySelector('aside')!.className).toContain('translate-x-0');
    expect(container.querySelector('div[aria-hidden="true"]')).not.toBeNull();
  });

  it('closes when the overlay or a nav link is clicked', () => {
    const onClose = vi.fn();
    const { container } = renderSidebar(true, onClose);
    fireEvent.click(container.querySelector('div[aria-hidden="true"]')!);
    expect(onClose).toHaveBeenCalledTimes(1);
    fireEvent.click(container.querySelector('aside a')!);
    expect(onClose).toHaveBeenCalledTimes(2);
  });
});
