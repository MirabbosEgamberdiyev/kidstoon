/** YYYY-MM-DD for the Asia/Tashkent calendar day (slicing an ISO/UTC string shifts items near midnight). */
export const tashkentDayKey = (d: Date): string =>
  d.toLocaleDateString('en-CA', { timeZone: 'Asia/Tashkent' });
