import React, { useState } from 'react';
import { Search, BookOpen, Sparkles, Youtube, ShieldCheck, CreditCard, ChevronDown, ChevronUp, MessageSquare } from 'lucide-react';
import { Navbar } from '../../components/Navbar';
import { Footer } from '../../components/Footer';
import { useTranslation } from '../../i18n';

export const HelpCenterPage: React.FC = () => {
  const { t } = useTranslation();
  const [searchQuery, setSearchQuery] = useState('');
  const [activeCategory, setActiveCategory] = useState<string>('all');
  const [openArticle, setOpenArticle] = useState<string | null>(null);

  const categories = [
    { id: 'all', label: t('help_cat_all'), icon: BookOpen },
    { id: 'getting-started', label: t('help_cat_getting_started'), icon: Sparkles },
    { id: 'youtube', label: t('help_cat_youtube'), icon: Youtube },
    { id: 'safety', label: t('help_cat_safety'), icon: ShieldCheck },
    { id: 'billing', label: t('help_cat_billing'), icon: CreditCard },
  ];

  const articles = [
    {
      id: 'art-1',
      category: 'getting-started',
      title: t('help_art1_title'),
      content: t('help_art1_body'),
    },
    {
      id: 'art-2',
      category: 'getting-started',
      title: t('help_art2_title'),
      content: t('help_art2_body'),
    },
    {
      id: 'art-3',
      category: 'youtube',
      title: t('help_art3_title'),
      content: t('help_art3_body'),
    },
    {
      id: 'art-4',
      category: 'youtube',
      title: t('help_art4_title'),
      content: t('help_art4_body'),
    },
    {
      id: 'art-5',
      category: 'safety',
      title: t('help_art5_title'),
      content: t('help_art5_body'),
    },
    {
      id: 'art-6',
      category: 'billing',
      title: t('help_art6_title'),
      content: t('help_art6_body'),
    },
  ];

  const filteredArticles = articles.filter((art) => {
    if (activeCategory !== 'all' && art.category !== activeCategory) return false;
    if (searchQuery.trim() !== '') {
      const q = searchQuery.toLowerCase();
      return art.title.toLowerCase().includes(q) || art.content.toLowerCase().includes(q);
    }
    return true;
  });

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100 transition-colors">
      <Navbar />

      <main className="flex-1 py-16 px-4 sm:px-6 lg:px-8 max-w-6xl mx-auto w-full">
        {/* Search Banner */}
        <div className="text-center max-w-2xl mx-auto space-y-4 mb-12">
          <h1 className="text-3xl sm:text-4xl font-black text-slate-900 dark:text-white">
            {t('help_title')}
          </h1>
          <p className="text-sm text-slate-600 dark:text-slate-400">
            {t('help_subtitle')}
          </p>

          <div className="relative pt-2">
            <Search className="w-5 h-5 text-slate-400 absolute left-4 top-1/2 -translate-y-1/2 mt-1 pointer-events-none" />
            <input
              type="text"
              placeholder={t('help_search_placeholder')}
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              className="w-full pl-12 pr-4 py-3.5 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-sm shadow-sm focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
          </div>
        </div>

        {/* Categories Pills */}
        <div className="flex flex-wrap items-center justify-center gap-2 mb-10">
          {categories.map((cat) => {
            const Icon = cat.icon;
            return (
              <button
                key={cat.id}
                onClick={() => setActiveCategory(cat.id)}
                className={`flex items-center gap-2 px-4 py-2 rounded-xl text-xs font-bold transition-all ${
                  activeCategory === cat.id
                    ? 'bg-indigo-600 text-white shadow-sm'
                    : 'bg-white dark:bg-slate-900 text-slate-600 dark:text-slate-400 border border-slate-200 dark:border-slate-800 hover:bg-slate-100 dark:hover:bg-slate-800'
                }`}
              >
                <Icon className="w-3.5 h-3.5" />
                <span>{cat.label}</span>
              </button>
            );
          })}
        </div>

        {/* Articles List */}
        <div className="space-y-4 mb-16">
          {filteredArticles.length === 0 ? (
            <div className="text-center py-12 text-slate-500 text-sm">
              {t('help_no_results')}
            </div>
          ) : (
            filteredArticles.map((art) => (
              <div
                key={art.id}
                className="bg-white dark:bg-slate-900 rounded-2xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden"
              >
                <button
                  onClick={() => setOpenArticle(openArticle === art.id ? null : art.id)}
                  className="w-full p-5 text-left flex items-center justify-between gap-4 font-bold text-slate-900 dark:text-white hover:text-indigo-600 dark:hover:text-indigo-400 transition-colors"
                >
                  <span className="text-base">{art.title}</span>
                  {openArticle === art.id ? (
                    <ChevronUp className="w-5 h-5 text-indigo-600 flex-shrink-0" />
                  ) : (
                    <ChevronDown className="w-5 h-5 text-slate-400 flex-shrink-0" />
                  )}
                </button>

                {openArticle === art.id && (
                  <div className="px-5 pb-6 pt-2 border-t border-slate-100 dark:border-slate-800/80 text-sm text-slate-600 dark:text-slate-300 leading-relaxed whitespace-pre-line">
                    {art.content}
                  </div>
                )}
              </div>
            ))
          )}
        </div>

        {/* Need more help banner */}
        <div className="p-8 rounded-3xl bg-indigo-50 dark:bg-indigo-950/40 border border-indigo-200 dark:border-indigo-800 text-center space-y-3">
          <div className="w-12 h-12 rounded-2xl bg-indigo-600 text-white flex items-center justify-center mx-auto shadow-md">
            <MessageSquare className="w-6 h-6" />
          </div>
          <h3 className="text-lg font-bold text-slate-900 dark:text-white">
            {t('help_more_title')}
          </h3>
          <p className="text-xs text-slate-600 dark:text-slate-400 max-w-md mx-auto">
            {t('help_more_desc')}
          </p>
          <div className="pt-2">
            <a
              href="https://t.me/kidstoon_support"
              target="_blank"
              rel="noopener noreferrer"
              className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-indigo-600 text-white text-xs font-bold hover:bg-indigo-700 transition-colors"
            >
              <span>{t('help_telegram_bot')}</span>
            </a>
          </div>
        </div>
      </main>

      <Footer />
    </div>
  );
};
