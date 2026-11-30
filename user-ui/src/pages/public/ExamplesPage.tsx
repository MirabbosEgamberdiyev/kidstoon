import React, { useState } from 'react';
import { Play, Sparkles, Filter, X, Film, Volume2, CheckCircle2 } from 'lucide-react';
import { Navbar } from '../../components/Navbar';
import { Footer } from '../../components/Footer';
import { useTranslation } from '../../i18n';

interface ExampleItem {
  id: string;
  title: string;
  category: 'ertak' | 'talimiy' | 'musiqiy';
  format: '16:9' | '9:16';
  language: 'uz' | 'ru' | 'en';
  age: string;
  duration: string;
  gradient: string;
  description: string;
  prompt: string;
  lyricsSnippet: string;
}

export const ExamplesPage: React.FC = () => {
  const { t } = useTranslation();
  const [selectedCategory, setSelectedCategory] = useState<string>('all');
  const [selectedFormat, setSelectedFormat] = useState<string>('all');
  const [selectedLang, setSelectedLang] = useState<string>('all');
  const [activeVideo, setActiveVideo] = useState<ExampleItem | null>(null);

  const examples: ExampleItem[] = [
    {
      id: 'ex-1',
      title: t('examples_ex1_title'),
      category: 'ertak',
      format: '16:9',
      language: 'uz',
      age: `2-5 ${t('examples_age_years')}`,
      duration: '02:15',
      gradient: 'from-amber-400 to-orange-500',
      description: t('examples_ex1_desc'),
      prompt: t('examples_ex1_prompt'),
      lyricsSnippet: "Ayiqchamiz mitti-yu, qorni esa to'q,\nAsal izlab o'rmonda, hech tinimi yo'q...",
    },
    {
      id: 'ex-2',
      title: t('examples_ex2_title'),
      category: 'talimiy',
      format: '9:16',
      language: 'uz',
      age: `3-6 ${t('examples_age_years')}`,
      duration: '00:58',
      gradient: 'from-indigo-500 to-purple-600',
      description: t('examples_ex2_desc'),
      prompt: t('examples_ex2_prompt'),
      lyricsSnippet: "A - Anor, B - Baliqcha, quvnaymiz birga,\nHarflarni o'rganamiz sho'x qo'shiq bilan...",
    },
    {
      id: 'ex-3',
      title: t('examples_ex3_title'),
      category: 'musiqiy',
      format: '16:9',
      language: 'uz',
      age: `4-7 ${t('examples_age_years')}`,
      duration: '01:45',
      gradient: 'from-pink-500 to-rose-600',
      description: t('examples_ex3_desc'),
      prompt: t('examples_ex3_prompt'),
      lyricsSnippet: "Sakrar sakrar koptokcha, sakrar balandga,\nDo'stlarim bilan birga chiqdim maydonga...",
    },
    {
      id: 'ex-4',
      title: t('examples_ex4_title'),
      category: 'musiqiy',
      format: '16:9',
      language: 'ru',
      age: `2-5 ${t('examples_age_years')}`,
      duration: '02:05',
      gradient: 'from-sky-400 to-blue-600',
      description: t('examples_ex4_desc'),
      prompt: t('examples_ex4_prompt'),
      lyricsSnippet: "Чух-чух-чух, летит вперед паровозик наш,\nПо полям и по лесам в сказочный вояж...",
    },
    {
      id: 'ex-5',
      title: t('examples_ex5_title'),
      category: 'talimiy',
      format: '9:16',
      language: 'en',
      age: `3-6 ${t('examples_age_years')}`,
      duration: '00:45',
      gradient: 'from-emerald-400 to-teal-600',
      description: t('examples_ex5_desc'),
      prompt: t('examples_ex5_prompt'),
      lyricsSnippet: "One little, two little, three little stars,\nLighting up the cozy night from afar...",
    },
    {
      id: 'ex-6',
      title: t('examples_ex6_title'),
      category: 'ertak',
      format: '16:9',
      language: 'uz',
      age: `4-8 ${t('examples_age_years')}`,
      duration: '03:10',
      gradient: 'from-violet-500 to-fuchsia-600',
      description: t('examples_ex6_desc'),
      prompt: t('examples_ex6_prompt'),
      lyricsSnippet: "Men bo'g'irsoq, bo'g'irsoq, un va yog'dan bo'ldim oq,\nO'rmon bo'ylab yuguraman qilib quvnoq shovqin-soq...",
    },
  ];

  const categoryLabel: Record<ExampleItem['category'], string> = {
    ertak: t('examples_tag_stories'),
    talimiy: t('examples_tag_educational'),
    musiqiy: t('examples_tag_musical'),
  };

  const filteredExamples = examples.filter((ex) => {
    if (selectedCategory !== 'all' && ex.category !== selectedCategory) return false;
    if (selectedFormat !== 'all' && ex.format !== selectedFormat) return false;
    if (selectedLang !== 'all' && ex.language !== selectedLang) return false;
    return true;
  });

  return (
    <div className="min-h-screen flex flex-col bg-slate-50 dark:bg-slate-950 text-slate-800 dark:text-slate-100 transition-colors">
      <Navbar />

      <main className="flex-1 py-16 px-4 sm:px-6 lg:px-8 max-w-7xl mx-auto w-full">
        {/* Header */}
        <div className="text-center max-w-3xl mx-auto space-y-4 mb-12">
          <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-indigo-100 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 text-xs font-bold">
            <Sparkles className="w-3.5 h-3.5" />
            <span>{t('examples_badge')}</span>
          </div>
          <h1 className="text-3xl sm:text-5xl font-black tracking-tight text-slate-900 dark:text-white">
            {t('examples_title')}
          </h1>
          <p className="text-base text-slate-600 dark:text-slate-400">
            {t('examples_subtitle')}
          </p>
        </div>

        {/* Filters */}
        <div className="bg-white dark:bg-slate-900 rounded-2xl p-4 border border-slate-200 dark:border-slate-800 shadow-sm mb-10 flex flex-wrap items-center justify-between gap-4">
          <div className="flex items-center gap-2 text-xs font-bold text-slate-400 uppercase tracking-wider">
            <Filter className="w-4 h-4 text-indigo-500" />
            <span>{t('examples_filters')}</span>
          </div>

          <div className="flex flex-wrap items-center gap-3">
            {/* Category Filter */}
            <select
              value={selectedCategory}
              onChange={(e) => setSelectedCategory(e.target.value)}
              className="text-xs font-semibold px-3 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 border-none text-slate-700 dark:text-slate-200 cursor-pointer"
            >
              <option value="all">{t('examples_all_topics')}</option>
              <option value="ertak">{t('examples_cat_stories')}</option>
              <option value="talimiy">{t('examples_cat_educational')}</option>
              <option value="musiqiy">{t('examples_cat_musical')}</option>
            </select>

            {/* Format Filter */}
            <select
              value={selectedFormat}
              onChange={(e) => setSelectedFormat(e.target.value)}
              className="text-xs font-semibold px-3 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 border-none text-slate-700 dark:text-slate-200 cursor-pointer"
            >
              <option value="all">{t('examples_all_formats')}</option>
              <option value="16:9">{t('examples_format_landscape')}</option>
              <option value="9:16">{t('examples_format_shorts')}</option>
            </select>

            {/* Language Filter */}
            <select
              value={selectedLang}
              onChange={(e) => setSelectedLang(e.target.value)}
              className="text-xs font-semibold px-3 py-2 rounded-xl bg-slate-100 dark:bg-slate-800 border-none text-slate-700 dark:text-slate-200 cursor-pointer"
            >
              <option value="all">{t('examples_all_languages')}</option>
              <option value="uz">O'zbekcha</option>
              <option value="ru">Русский</option>
              <option value="en">English</option>
            </select>
          </div>
        </div>

        {/* Gallery Grid */}
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-8">
          {filteredExamples.map((item) => (
            <div
              key={item.id}
              onClick={() => setActiveVideo(item)}
              className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-xl hover:-translate-y-1 transition-all cursor-pointer group flex flex-col justify-between"
            >
              <div>
                <div
                  className={`h-48 bg-gradient-to-tr ${item.gradient} p-6 relative flex flex-col justify-between text-white overflow-hidden`}
                >
                  <div className="flex items-center justify-between z-10">
                    <span className="px-2.5 py-1 rounded-full bg-black/40 backdrop-blur-sm text-xs font-bold uppercase tracking-wider">
                      {categoryLabel[item.category]}
                    </span>
                    <span className="px-2.5 py-1 rounded-full bg-black/40 backdrop-blur-sm text-xs font-mono">
                      {item.format}
                    </span>
                  </div>

                  <div className="w-14 h-14 rounded-full bg-white/20 backdrop-blur-sm flex items-center justify-center mx-auto text-white group-hover:bg-white group-hover:text-slate-900 group-hover:scale-110 transition-all shadow-lg z-10">
                    <Play className="w-6 h-6 fill-current translate-x-0.5" />
                  </div>

                  <div className="flex items-center justify-between text-xs font-semibold z-10">
                    <span>{item.age}</span>
                    <span>{item.duration}</span>
                  </div>

                  <div className="absolute inset-0 bg-black/10 group-hover:bg-black/0 transition-colors" />
                </div>

                <div className="p-6 space-y-2">
                  <h3 className="font-extrabold text-lg text-slate-900 dark:text-white group-hover:text-indigo-600 dark:group-hover:text-indigo-400 transition-colors">
                    {item.title}
                  </h3>
                  <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed line-clamp-2">
                    {item.description}
                  </p>
                </div>
              </div>

              <div className="px-6 pb-6 pt-2 border-t border-slate-100 dark:border-slate-800/80 flex items-center justify-between text-xs text-indigo-600 dark:text-indigo-400 font-bold">
                <span>{t('examples_view_prompt')}</span>
                <Play className="w-3.5 h-3.5 fill-current" />
              </div>
            </div>
          ))}
        </div>

        {/* Video Preview Modal */}
        {activeVideo && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/80 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl max-w-2xl w-full border border-slate-200 dark:border-slate-800 shadow-2xl overflow-hidden relative animate-in fade-in zoom-in-95">
              <button
                onClick={() => setActiveVideo(null)}
                className="absolute top-4 right-4 z-20 p-2 rounded-full bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-300 hover:bg-slate-200"
              >
                <X className="w-5 h-5" />
              </button>

              <div
                className={`aspect-video bg-gradient-to-tr ${activeVideo.gradient} relative flex items-center justify-center p-8 text-white`}
              >
                <div className="text-center space-y-3">
                  <div className="w-16 h-16 rounded-full bg-white/20 backdrop-blur-sm flex items-center justify-center mx-auto text-white shadow-xl">
                    <Play className="w-8 h-8 fill-current translate-x-0.5" />
                  </div>
                  <h4 className="text-xl font-black">{activeVideo.title}</h4>
                  <p className="text-xs text-white/80">{activeVideo.duration} • {activeVideo.format} • {activeVideo.age}</p>
                </div>
              </div>

              <div className="p-6 space-y-4">
                <div>
                  <h5 className="text-xs font-bold uppercase tracking-wider text-slate-400 mb-1">
                    {t('examples_prompt_label')}
                  </h5>
                  <p className="text-xs bg-slate-100 dark:bg-slate-800 p-3 rounded-xl font-mono text-slate-700 dark:text-slate-300">
                    "{activeVideo.prompt}"
                  </p>
                </div>

                <div>
                  <h5 className="text-xs font-bold uppercase tracking-wider text-slate-400 mb-1">
                    {t('examples_lyrics_label')}
                  </h5>
                  <p className="text-xs italic bg-indigo-50/50 dark:bg-indigo-950/40 p-3 rounded-xl text-indigo-900 dark:text-indigo-200 whitespace-pre-line">
                    {activeVideo.lyricsSnippet}
                  </p>
                </div>

                <div className="pt-2 flex justify-end">
                  <button
                    onClick={() => setActiveVideo(null)}
                    className="px-5 py-2 rounded-xl text-xs font-bold bg-indigo-600 text-white hover:bg-indigo-700"
                  >
                    {t('examples_close')}
                  </button>
                </div>
              </div>
            </div>
          </div>
        )}
      </main>

      <Footer />
    </div>
  );
};
