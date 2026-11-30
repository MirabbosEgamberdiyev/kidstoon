import { describe, it, expect } from 'vitest';
import { tashkentDayKey } from '../utils/dates';

describe('tashkentDayKey', () => {
  it('uses the Asia/Tashkent calendar day, not UTC', () => {
    // 2026-03-01 20:30 UTC is already 2026-03-02 01:30 in Tashkent (UTC+5)
    expect(tashkentDayKey(new Date('2026-03-01T20:30:00Z'))).toBe('2026-03-02');
    expect(new Date('2026-03-01T20:30:00Z').toISOString().slice(0, 10)).toBe('2026-03-01');
  });

  it('keeps the same day for midday times', () => {
    expect(tashkentDayKey(new Date('2026-03-01T07:00:00Z'))).toBe('2026-03-01');
  });
});
