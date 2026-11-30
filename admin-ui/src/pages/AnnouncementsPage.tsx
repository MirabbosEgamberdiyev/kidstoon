import React, { useEffect, useState } from 'react';
import { staffApi } from '../api/client';
import { Announcement } from '../types';
import { Megaphone, Plus, Trash2, AlertCircle, Info, AlertTriangle, X } from 'lucide-react';
import { useTranslation } from '../i18n';
import type { TranslationKey } from '../i18n';

export const AnnouncementsPage: React.FC = () => {
  const { t, formatDateTime } = useTranslation();
  const [announcements, setAnnouncements] = useState<Announcement[]>([]);
  const [isLoading, setIsLoading] = useState(true);

  // New announcement modal
  const [showModal, setShowModal] = useState(false);
  const [title, setTitle] = useState('');
  const [message, setMessage] = useState('');
  const [type, setType] = useState<'INFO' | 'WARNING' | 'ALERT'>('INFO');
  const [isSubmitting, setIsSubmitting] = useState(false);

  const typeLabel = (v: string) => {
    const k = ('announcements.type.' + v) as TranslationKey;
    const r = t(k);
    return r === k ? v : r;
  };

  const loadAnnouncements = async () => {
    try {
      setIsLoading(true);
      const res = await staffApi.listAnnouncements();
      setAnnouncements(res || []);
    } catch (err) {
      console.error('Failed to load announcements', err);
    } finally {
      setIsLoading(false);
    }
  };

  useEffect(() => {
    loadAnnouncements();
  }, []);

  const handleCreateAnnouncement = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!title || !message) return;
    setIsSubmitting(true);
    try {
      await staffApi.createAnnouncement({ title, message, type });
      setShowModal(false);
      setTitle('');
      setMessage('');
      await loadAnnouncements();
    } catch (err) {
      console.error('Failed to create announcement', err);
    } finally {
      setIsSubmitting(false);
    }
  };

  const handleDeleteAnnouncement = async (id: string) => {
    try {
      await staffApi.deleteAnnouncement(id);
      await loadAnnouncements();
    } catch (err) {
      console.error('Failed to delete announcement', err);
    }
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold text-white tracking-tight">{t('announcements.title')}</h1>
          <p className="text-sm text-slate-400 mt-1">
            {t('announcements.subtitle')}
          </p>
        </div>

        <button
          onClick={() => setShowModal(true)}
          className="flex items-center space-x-2 px-4 py-2 bg-indigo-600 hover:bg-indigo-500 text-white rounded-lg text-xs font-semibold transition"
        >
          <Plus className="w-4 h-4" />
          <span>{t('announcements.new')}</span>
        </button>
      </div>

      <div className="grid grid-cols-1 gap-4">
        {isLoading ? (
          <div className="py-12 text-center text-slate-500 text-sm">{t('announcements.loading')}</div>
        ) : announcements.length === 0 ? (
          <div className="bg-slate-900 border border-slate-800 rounded-xl p-8 text-center text-slate-500 text-sm">
            {t('announcements.empty')}
          </div>
        ) : (
          announcements.map((a) => (
            <div
              key={a.id}
              className="p-5 bg-slate-900 border border-slate-800 rounded-xl flex items-start justify-between gap-4"
            >
              <div className="flex items-start space-x-3.5">
                <div className="mt-0.5">
                  {a.type === 'ALERT' ? (
                    <AlertCircle className="w-5 h-5 text-rose-400" />
                  ) : a.type === 'WARNING' ? (
                    <AlertTriangle className="w-5 h-5 text-amber-400" />
                  ) : (
                    <Info className="w-5 h-5 text-sky-400" />
                  )}
                </div>
                <div className="space-y-1">
                  <div className="flex items-center space-x-2">
                    <h3 className="font-semibold text-white text-base">{a.title}</h3>
                    <span
                      className={`px-2 py-0.5 rounded text-[10px] font-bold uppercase ${
                        a.type === 'ALERT'
                          ? 'bg-rose-500/10 text-rose-400 border border-rose-500/20'
                          : a.type === 'WARNING'
                          ? 'bg-amber-500/10 text-amber-400 border border-amber-500/20'
                          : 'bg-sky-500/10 text-sky-400 border border-sky-500/20'
                      }`}
                    >
                      {typeLabel(a.type)}
                    </span>
                  </div>
                  <p className="text-sm text-slate-300">{a.message}</p>
                  <div className="text-xs text-slate-500 font-mono pt-1">
                    {t('announcements.created', { date: formatDateTime(a.createdAt, '') })}
                  </div>
                </div>
              </div>

              <button
                onClick={() => handleDeleteAnnouncement(a.id)}
                title={t('announcements.delete')}
                className="p-2 text-slate-400 hover:text-rose-400 hover:bg-slate-800 rounded-lg transition shrink-0"
              >
                <Trash2 className="w-4 h-4" />
              </button>
            </div>
          ))
        )}
      </div>

      {/* New Announcement Modal */}
      {showModal && (
        <div className="fixed inset-0 z-50 bg-black/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="bg-slate-900 border border-slate-800 rounded-2xl max-w-md w-full p-6 shadow-2xl relative">
            <button
              onClick={() => setShowModal(false)}
              className="absolute right-5 top-5 text-slate-400 hover:text-white"
            >
              <X className="w-5 h-5" />
            </button>

            <form onSubmit={handleCreateAnnouncement} className="space-y-4">
              <h3 className="text-lg font-bold text-white">{t('announcements.modal.title')}</h3>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('announcements.modal.severity')}
                </label>
                <select
                  value={type}
                  onChange={(e) => setType(e.target.value as 'INFO' | 'WARNING' | 'ALERT')}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                >
                  <option value="INFO">{t('announcements.typeOption.INFO')}</option>
                  <option value="WARNING">{t('announcements.typeOption.WARNING')}</option>
                  <option value="ALERT">{t('announcements.typeOption.ALERT')}</option>
                </select>
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('announcements.modal.titleLabel')}
                </label>
                <input
                  type="text"
                  required
                  placeholder={t('announcements.modal.titlePlaceholder')}
                  value={title}
                  onChange={(e) => setTitle(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                />
              </div>

              <div>
                <label className="block text-xs font-semibold uppercase text-slate-400 mb-1">
                  {t('announcements.modal.message')}
                </label>
                <textarea
                  required
                  rows={3}
                  placeholder={t('announcements.modal.messagePlaceholder')}
                  value={message}
                  onChange={(e) => setMessage(e.target.value)}
                  className="w-full bg-slate-950 border border-slate-800 rounded-lg p-2.5 text-sm text-slate-100"
                ></textarea>
              </div>

              <div className="flex space-x-3 pt-2">
                <button
                  type="button"
                  onClick={() => setShowModal(false)}
                  className="flex-1 bg-slate-800 hover:bg-slate-700 text-slate-300 py-2 rounded-lg text-sm"
                >
                  {t('common.cancel')}
                </button>
                <button
                  type="submit"
                  disabled={isSubmitting || !title || !message}
                  className="flex-1 bg-indigo-600 hover:bg-indigo-500 text-white font-medium py-2 rounded-lg text-sm transition disabled:opacity-50"
                >
                  {isSubmitting ? t('announcements.modal.submitting') : t('announcements.modal.submit')}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
};
