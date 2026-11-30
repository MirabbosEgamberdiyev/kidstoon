import React, { useEffect, useState } from 'react';
import { PlusCircle, Trash2, CheckCircle2, AlertCircle } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useTranslation } from '../../i18n';
import { apiClient } from '../../api/client';
import { CharacterResponse, SeriesResponse } from '../../types/api';

/** Stored (data) name for the implicit series; intentionally not localized. */
const DEFAULT_SERIES_NAME = 'Asosiy Seriya';

export const CharactersPage: React.FC = () => {
  const { t } = useTranslation();
  const [characters, setCharacters] = useState<CharacterResponse[]>([]);
  const [seriesList, setSeriesList] = useState<SeriesResponse[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const [modalOpen, setModalOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const [selectedSeriesId, setSelectedSeriesId] = useState('');
  const [newSeriesName, setNewSeriesName] = useState('');
  const [newPrompt, setNewPrompt] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const loadData = async () => {
    setLoading(true);
    setError(null);
    try {
      const [charsRes, seriesRes] = await Promise.all([
        apiClient<CharacterResponse[]>('/characters'),
        apiClient<SeriesResponse[]>('/series'),
      ]);
      setCharacters(Array.isArray(charsRes) ? charsRes : []);
      const sList = Array.isArray(seriesRes) ? seriesRes : [];
      setSeriesList(sList);
      if (sList.length > 0 && !selectedSeriesId) {
        setSelectedSeriesId(sList[0].id);
      }
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('chars_load_failed'));
    } finally {
      setLoading(false);
    }
  };

  useEffect(() => {
    void loadData();
  }, []);

  const handleAddCharacter = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName.trim() || !newPrompt.trim()) return;
    setError(null);
    setSubmitting(true);

    try {
      let targetSeriesId = selectedSeriesId;
      if (!targetSeriesId) {
        const createdSeries = await apiClient<SeriesResponse>('/series', {
          method: 'POST',
          body: JSON.stringify({
            name: newSeriesName.trim() || DEFAULT_SERIES_NAME,
            description: 'Default animation series',
          }),
        });
        targetSeriesId = createdSeries.id;
      }

      await apiClient<CharacterResponse>('/characters', {
        method: 'POST',
        body: JSON.stringify({
          seriesId: targetSeriesId,
          name: newName.trim(),
          visualDescriptionEn: newPrompt.trim(),
        }),
      });

      setModalOpen(false);
      setNewName('');
      setNewSeriesName('');
      setNewPrompt('');
      await loadData();
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('chars_create_failed'));
    } finally {
      setSubmitting(false);
    }
  };

  const handleDeleteCharacter = async (id: string) => {
    if (!window.confirm(t('chars_confirm_delete'))) return;
    setError(null);
    try {
      await apiClient(`/characters/${id}`, { method: 'DELETE' });
      setCharacters((prev) => prev.filter((c) => c.id !== id));
    } catch (err: unknown) {
      setError(err instanceof Error ? err.message : t('chars_delete_failed'));
    }
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              {t('chars_title')}
            </h1>
            <p className="text-xs text-slate-500">
              {t('chars_subtitle')}
            </p>
          </div>

          <button
            type="button"
            onClick={() => setModalOpen(true)}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-indigo-600 hover:bg-indigo-700 text-white font-bold text-xs shadow transition-colors"
          >
            <PlusCircle className="w-4 h-4" />
            <span>{t('chars_new_btn')}</span>
          </button>
        </div>

        {error && (
          <div role="alert" className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 text-red-700 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 flex-shrink-0" />
            <span>{error}</span>
          </div>
        )}

        {loading ? (
          <div className="py-12 text-center text-xs text-slate-400">{t('chars_loading')}</div>
        ) : characters.length === 0 ? (
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-10 border border-slate-200 dark:border-slate-800 text-center text-xs text-slate-400">
            {t('chars_empty')}
          </div>
        ) : (
          <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
            {characters.map((c) => (
              <div
                key={c.id}
                className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col justify-between"
              >
                <div>
                  <div className="h-36 bg-gradient-to-tr from-indigo-500 to-pink-500 p-4 flex flex-col justify-between text-white">
                    <div className="flex justify-between items-center text-xs">
                      <span className="px-2.5 py-0.5 rounded-full bg-black/40 font-semibold">
                        {c.seriesTitle || t('chars_no_series')}
                      </span>
                      {c.seed != null && (
                        <span className="px-2 py-0.5 rounded-md bg-white/20 font-mono text-[10px]">
                          seed:{c.seed}
                        </span>
                      )}
                    </div>
                    <h3 className="font-black text-xl">{c.name}</h3>
                  </div>

                  <div className="p-5 space-y-2">
                    <div className="text-[10px] uppercase font-bold text-slate-400">{t('chars_visual_label')}</div>
                    <p className="text-xs text-slate-600 dark:text-slate-400 line-clamp-3 leading-relaxed">
                      {c.visualDescriptionEn}
                    </p>
                  </div>
                </div>

                <div className="p-4 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between text-xs">
                  <span className="text-emerald-500 font-bold flex items-center gap-1">
                    <CheckCircle2 className="w-3.5 h-3.5" /> {t('chars_saved')}
                  </span>
                  <button
                    type="button"
                    onClick={() => void handleDeleteCharacter(c.id)}
                    className="p-1.5 text-slate-400 hover:text-red-500"
                    title={t('chars_delete')}
                  >
                    <Trash2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            ))}
          </div>
        )}

        {modalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 max-w-md w-full border border-slate-200 dark:border-slate-800 shadow-2xl space-y-4">
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">
                {t('chars_modal_title')}
              </h3>

              <form onSubmit={handleAddCharacter} className="space-y-4 text-xs">
                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    {t('chars_name_label')}
                  </label>
                  <input
                    type="text"
                    required
                    value={newName}
                    onChange={(e) => setNewName(e.target.value)}
                    placeholder={t('chars_name_ph')}
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                  />
                </div>

                {seriesList.length > 0 ? (
                  <div>
                    <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                      {t('chars_series_label')}
                    </label>
                    <select
                      value={selectedSeriesId}
                      onChange={(e) => setSelectedSeriesId(e.target.value)}
                      className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                    >
                      {seriesList.map((s) => (
                        <option key={s.id} value={s.id}>
                          {s.name}
                        </option>
                      ))}
                    </select>
                  </div>
                ) : (
                  <div>
                    <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                      {t('chars_new_series_label')}
                    </label>
                    <input
                      type="text"
                      required
                      value={newSeriesName}
                      onChange={(e) => setNewSeriesName(e.target.value)}
                      placeholder={t('chars_new_series_ph')}
                      className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                    />
                  </div>
                )}

                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    {t('chars_prompt_label')}
                  </label>
                  <textarea
                    rows={3}
                    required
                    value={newPrompt}
                    onChange={(e) => setNewPrompt(e.target.value)}
                    placeholder="Friendly cartoon bear in bright yellow vest, 3D Pixar style"
                    className="w-full p-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs"
                  />
                </div>

                <div className="pt-2 flex items-center justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setModalOpen(false)}
                    className="px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-slate-600 font-bold"
                  >
                    {t('chars_cancel')}
                  </button>
                  <button
                    type="submit"
                    disabled={submitting}
                    className="px-5 py-2 rounded-xl bg-indigo-600 text-white font-bold disabled:opacity-50"
                  >
                    {submitting ? t('chars_saving') : t('chars_save')}
                  </button>
                </div>
              </form>
            </div>
          </div>
        )}
      </div>
    </AppLayout>
  );
};
