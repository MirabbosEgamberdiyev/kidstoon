import React, { useEffect, useMemo, useState } from 'react';
import { Calendar as CalendarIcon, Clock, AlertCircle } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useTranslation } from '../../i18n';
import { apiClient } from '../../api/client';
import { DistributionTargetResponse } from '../../types/api';

/** YYYY-MM-DD for the Asia/Tashkent calendar day (UTC slicing shifts items near midnight). */
const tashkentDayKey = (d: Date): string => d.toLocaleDateString('en-CA', { timeZone: 'Asia/Tashkent' });

export const CalendarPage: React.FC = () => {
  const { t, locale } = useTranslation();
  const dateLocale = locale === 'ru' ? 'ru-RU' : locale === 'en' ? 'en-US' : 'uz-UZ';
  const [targets, setTargets] = useState<DistributionTargetResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selectedDayKey, setSelectedDayKey] = useState<string>('');

  const days = useMemo(() => {
    const result: Array<{ key: string; weekday: string; label: string }> = [];
    const now = new Date();
    for (let i = 0; i < 7; i++) {
      const d = new Date(now.getTime() + i * 86_400_000);
      const key = tashkentDayKey(d);
      result.push({
        key,
        weekday: d.toLocaleDateString(dateLocale, { weekday: 'short', timeZone: 'Asia/Tashkent' }),
        label: d.toLocaleDateString(dateLocale, { day: 'numeric', month: 'short', timeZone: 'Asia/Tashkent' }),
      });
    }
    return result;
  }, [dateLocale]);

  useEffect(() => {
    if (!selectedDayKey && days.length > 0) {
      setSelectedDayKey(days[0].key);
    }
  }, [days, selectedDayKey]);

  const loadCalendar = async () => {
    setLoading(true);
    setError(null);
    try {
      const start = new Date();
      const end = new Date();
      end.setDate(end.getDate() + 14);
      const list = await apiClient<DistributionTargetResponse[]>(
        `/calendar?start=${encodeURIComponent(start.toISOString())}&end=${encodeURIComponent(end.toISOString())}`
      );
      setTargets(Array.isArray(list) ? list : []);
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('cal_load_error'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadCalendar();
  }, []);

  const handleDelayOneHour = async (target: DistributionTargetResponse) => {
    setError(null);
    try {
      const baseTime = target.publishAt ? new Date(target.publishAt).getTime() : Date.now();
      const nextIso = new Date(baseTime + 3600_000).toISOString();
      await apiClient(`/calendar/targets/${target.id}/reschedule`, {
        method: 'POST',
        body: JSON.stringify({ publishAt: nextIso }),
      });
      await loadCalendar();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('cal_reschedule_error'));
    }
  };

  const filteredTargets = targets.filter((tg) => {
    if (!selectedDayKey) return true;
    const itemDay = tg.publishAt ? tashkentDayKey(new Date(tg.publishAt)) : '';
    return itemDay === selectedDayKey;
  });

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div>
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
            {t('cal_title')}
          </h1>
          <p className="text-xs text-slate-500">
            {t('cal_subtitle')}
          </p>
        </div>

        {error && (
          <div role="alert" className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 text-red-700 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        <div className="grid grid-cols-7 gap-2 bg-white dark:bg-slate-900 p-3 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm">
          {days.map((d) => (
            <button
              key={d.key}
              type="button"
              onClick={() => setSelectedDayKey(d.key)}
              className={`p-3 rounded-2xl text-center transition-all ${
                selectedDayKey === d.key
                  ? 'bg-indigo-600 text-white shadow-md font-bold'
                  : 'hover:bg-slate-50 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-300'
              }`}
            >
              <div className="text-[11px] uppercase tracking-wider">{d.weekday}</div>
              <div className="text-sm font-black mt-0.5">{d.label}</div>
            </button>
          ))}
        </div>

        <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
          <div className="flex items-center justify-between border-b border-slate-100 dark:border-slate-800 pb-4">
            <h3 className="font-extrabold text-base text-slate-900 dark:text-white flex items-center gap-2">
              <CalendarIcon className="w-4 h-4 text-indigo-500" />
              <span>{t('cal_selected_day')}</span>
            </h3>
            <span className="text-xs text-slate-400">{filteredTargets.length} {t('cal_count_suffix')}</span>
          </div>

          {loading ? (
            <div className="py-10 text-center text-xs text-slate-400">{t('cal_loading')}</div>
          ) : filteredTargets.length === 0 ? (
            <div className="text-center py-10 text-xs text-slate-400">
              {t('cal_empty')}
            </div>
          ) : (
            <div className="space-y-3 pt-2">
              {filteredTargets.map((item) => (
                <div
                  key={item.id}
                  className="p-4 rounded-2xl border border-slate-200 dark:border-slate-800 flex items-center justify-between gap-4"
                >
                  <div className="flex items-center gap-4">
                    <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-indigo-50 dark:bg-indigo-950 text-indigo-600 text-xs font-bold font-mono">
                      <Clock className="w-3.5 h-3.5" />
                      <span>
                        {item.publishAt ? new Date(item.publishAt).toLocaleTimeString(dateLocale, { hour: '2-digit', minute: '2-digit', timeZone: 'Asia/Tashkent' }) : t('cal_queued')}
                      </span>
                    </div>
                    <div>
                      <h4 className="font-bold text-sm text-slate-900 dark:text-white">{item.title}</h4>
                      <div className="text-xs text-slate-400 mt-0.5">
                        {item.channelTitle} • {item.format} • {item.status}
                      </div>
                    </div>
                  </div>

                  <button
                    type="button"
                    onClick={() => void handleDelayOneHour(item)}
                    className="px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-semibold text-slate-600 dark:text-slate-300 hover:bg-slate-100"
                  >
                    {t('cal_delay_hour')}
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </AppLayout>
  );
};
