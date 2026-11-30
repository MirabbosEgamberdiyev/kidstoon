import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { ContentPage } from '../types';
import { FileText, Edit, CheckCircle2, BookOpen, Shield, X } from 'lucide-react';
import { useTranslation } from '../i18n';
import type { TranslationKey } from '../i18n';

export const ContentPagesPage: React.FC = () => {
  const { t, formatDate } = useTranslation();
  const [pages, setPages] = useState<ContentPage[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  // Edit modal
  const [editingPage, setEditingPage] = useState<ContentPage | null>(null);
  const [newTitle, setNewTitle] = useState('');
  const [newVersion, setNewVersion] = useState('');
  const [isSaving, setIsSaving] = useState(false);

  const categoryLabel = (c: string) => {
    const k = ('content.category.' + c) as TranslationKey;
    const v = t(k);
    return v === k ? c : v;
  };

  const loadPages = async () => {
    try {
      setIsLoading(true);
      const res = await staffApi.listContentPages();
      setPages(res || []);
    } catch (err) {
      console.error('Failed to load content pages', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadPages();
  }, []);

  const handleSavePage = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!editingPage) return;
    setIsSaving(true);
    try {
      await staffApi.updateContentPage(editingPage.id, {
        title: newTitle,
        version: newVersion,
      });
      setEditingPage(null);
      await loadPages();
    } catch (err) {
      console.error('Failed to update content page', err);
    } finally {
      setIsSaving(false);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('content.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('content.subtitle')}
          </p>
        </div>
      </div>

      <div className="bg-slate-900 border border-slate-800 rounded-xl overflow-hidden shadow-sm">
        <div className="overflow-x-auto">
          <table className="w-full text-left text-sm text-slate-300">
            <thead className="bg-slate-950/60 border-b border-slate-800 text-xs uppercase font-semibold text-slate-400">
              <tr>
                <th className="px-6 py-3.5">{t('content.col.title')}</th>
                <th className="px-6 py-3.5">{t('content.col.category')}</th>
                <th className="px-6 py-3.5">{t('content.col.slug')}</th>
                <th className="px-6 py-3.5">{t('content.col.version')}</th>
                <th className="px-6 py-3.5">{t('content.col.revised')}</th>
                <th className="px-6 py-3.5 text-right">{t('common.actions')}</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-slate-800/60">
              {isLoading ? (
                <tr>
                  <td colSpan={6} className="px-6 py-12 text-center text-slate-500">
                    {t('content.loading')}
                  </td>
                </tr>
              ) : (
                pages.map((p) => (
                  <tr key={p.id} className="hover:bg-slate-850/40 transition">
                    <td className="px-6 py-4">
                      <div className="font-semibold text-white flex items-center space-x-2">
                        {p.category === 'LEGAL' ? (
                          <Shield className="w-4 h-4 text-amber-400 shrink-0" />
                        ) : (
                          <BookOpen className="w-4 h-4 text-sky-400 shrink-0" />
                        )}
                        <span>{p.title}</span>
                      </div>
                    </td>
                    <td className="px-6 py-4">
                      <span
                        className={`px-2 py-0.5 rounded text-[10px] font-bold uppercase ${
                          p.category === 'LEGAL'
                            ? 'bg-amber-500/10 text-amber-400 border border-amber-500/20'
                            : 'bg-sky-500/10 text-sky-400 border border-sky-500/20'
                        }`}
                      >
                        {categoryLabel(p.category)}
                      </span>
                    </td>
                    <td className="px-6 py-4 font-mono text-xs text-slate-400">
                      /{p.slug}
                    </td>
                    <td className="px-6 py-4 font-mono text-xs font-bold text-indigo-400">
                      v{p.version}
                    </td>
                    <td className="px-6 py-4 text-xs text-slate-400 font-mono">
                      {formatDate(p.updatedAt)}
                    </td>
                    <td className="px-6 py-4 text-right">
                      <button
                        onClick={() => {
                          setEditingPage(p);
                          setNewTitle(p.title);
                          setNewVersion(p.version);
                        }}
                        className="inline-flex items-center space-x-1 px-2.5 py-1 bg-slate-800 hover:bg-slate-750 text-indigo-400 rounded text-xs font-semibold transition"
                      >
                        <Edit className="w-3.5 h-3.5" />
                        <span>{t('common.edit')}</span>
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Edit Page Modal */}
      {editingPage && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setEditingPage(null)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleSavePage} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('content.edit.title')}</h3>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('content.edit.docTitle')}
                </label>
                <input
                  type="text"
                  required
                  value={newTitle}
                  onChange={(e) => setNewTitle(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('content.edit.version')}
                </label>
                <input
                  type="text"
                  required
                  placeholder="2.1"
                  value={newVersion}
                  onChange={(e) => setNewVersion(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setEditingPage(null)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="submit"
                  disabled={isSaving || !newTitle}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isSaving ? t('common.saving') : t('content.edit.submit')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
