import type { Locale } from './translations';

export const TIME_ZONE = 'Asia/Tashkent';

const INTL_TAGS: Record<Locale, string> = {
  uz: 'uz-UZ',
  ru: 'ru-RU',
  en: 'en-US',
};

type DateInput = string | number | Date | null | undefined;

function toDate(value: DateInput): Date | null {
  if (value === null || value === undefined || value === '') return null;
  const d = value instanceof Date ? value : new Date(value);
  return Number.isNaN(d.getTime()) ? null : d;
}

export function intlTag(locale: Locale): string {
  return INTL_TAGS[locale] ?? INTL_TAGS.uz;
}

/** Date only (e.g. 26.11.2026), Asia/Tashkent. Returns fallback for empty/invalid input. */
export function formatDate(value: DateInput, locale: Locale, fallback = '-'): string {
  const d = toDate(value);
  if (!d) return fallback;
  return new Intl.DateTimeFormat(intlTag(locale), {
    timeZone: TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
  }).format(d);
}

/** Date and time, Asia/Tashkent. */
export function formatDateTime(value: DateInput, locale: Locale, fallback = '-'): string {
  const d = toDate(value);
  if (!d) return fallback;
  return new Intl.DateTimeFormat(intlTag(locale), {
    timeZone: TIME_ZONE,
    year: 'numeric',
    month: '2-digit',
    day: '2-digit',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(d);
}

/** Time only (HH:mm), Asia/Tashkent. */
export function formatTime(value: DateInput, locale: Locale, fallback = '-'): string {
  const d = toDate(value);
  if (!d) return fallback;
  return new Intl.DateTimeFormat(intlTag(locale), {
    timeZone: TIME_ZONE,
    hour: '2-digit',
    minute: '2-digit',
    hour12: false,
  }).format(d);
}

export function formatNumber(value: number, locale: Locale, options?: Intl.NumberFormatOptions): string {
  return new Intl.NumberFormat(intlTag(locale), options).format(value);
}

/** Currency amount; `currency` is an ISO code such as USD or UZS. */
export function formatCurrency(
  value: number,
  locale: Locale,
  currency = 'USD',
  options?: Intl.NumberFormatOptions
): string {
  return new Intl.NumberFormat(intlTag(locale), { style: 'currency', currency, ...options }).format(value);
}
