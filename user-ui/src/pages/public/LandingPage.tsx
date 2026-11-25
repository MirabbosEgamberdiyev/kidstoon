import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import {
  Sparkles,
  Play,
  ArrowRight,
  ShieldCheck,
  CheckCircle2,
  Tv,
  Music,
  Users,
  Youtube,
  Globe2,
  ChevronDown,
  ChevronUp,
  Star,
  Film,
  Zap,
} from 'lucide-react';
import { Navbar } from '../../components/Navbar';
import { Footer } from '../../components/Footer';
import { useTranslation } from '../../i18n';

export const LandingPage: React.FC = () => {
  const { t } = useTranslation();
  const [activeFaq, setActiveFaq] = useState<number | null>(null);
  const [currency, setCurrency] = useState<'UZS' | 'USD'>('UZS');

  const toggleFaq = (index: number) => {
    setActiveFaq(activeFaq === index ? null : index);
  };

  const sampleVideos = [
    {
      title: "Quvnoq Ayiqcha va Asal Sayri",
      category: "Ertaklar",
      format: "16:9 Landscape",
      age: "2-5 yosh",
      gradient: "from-amber-400 to-orange-500",
      description: "O'rmon hayvonlari haqida quvnoq sarguzasht va tarbiyaviy qo'shiq.",
    },
    {
      title: "Alifbo Qo'shig'i (A dan Z gacha)",
      category: "Ta'limiy",
      format: "9:16 Shorts",
      age: "3-6 yosh",
      gradient: "from-indigo-500 to-purple-600",
      description: "Bolalar uchun harflarni oson va ohangdor yodlatuvchi musiqiy video.",
    },
    {
      title: "Sehrli Koptokcha Sarguzashti",
      category: "Musiqiy",
      format: "16:9 Landscape",
      age: "4-7 yosh",
      gradient: "from-pink-500 to-rose-600",
      description: "Do'stlik, o'rtoqlashish va hamjihatlik haqidagi ibratli hikoya.",
    },
  ];

  const faqs = [
    {
      q: "Yaratilgan multfilmlarni YouTube da monetizatsiya qilsam bo'ladimi?",
      a: "Ha, albatta! Creator va Studio tariflarida yaratilgan barcha multfilmlarga to'liq tijoriy foydalanish huquqi (Commercial Rights) beriladi. Videolarni o'z kanalingizga yuklab, YouTube Partner Program orqali bemalol daromad qilishingiz mumkin.",
    },
    {
      q: "YouTube ning 'Made for Kids' va COPPA talablariga mos keladimi?",
      a: "KidsToon Studio aynan bolalar auditoriyasi talablari asosida arxitektura qilingan. Barcha videolar avtomatik ravishda YouTube ga selfDeclaredMadeForKids=true va containsSyntheticMedia=true parametrlari bilan joylanadi, bu esa kanalingizni jarimalar va bloklanishlardan himoya qiladi.",
    },
    {
      q: "Menga kompyuter yoki grafik dasturlar (Blender, After Effects) kerak bo'ladimi?",
      a: "Yo'q, mutlaqo kerak emas! Hamma narsa bulutda (Cloud GPU) ishlaydi. Siz faqat g'oyani kiritasiz, qolgan ssenariy, qahramon chizish, musiqa va video yig'ish jarayonini KidsToon Studio o'zi to'liq bajaradi.",
    },
    {
      q: "Bir multfilm yaratish uchun qancha vaqt ketadi?",
      a: "O'rtacha 2-3 daqiqalik to'liq ovozlashtirilgan musiqiy multfilm taxminan 3-7 daqiqa ichida to'liq tayyor bo'ladi.",
    },
    {
      q: "To'lovlarni qanday amalga oshirish mumkin?",
      a: "O'zbekiston ichidagi foydalanuvchilar uchun Payme, Click va Uzum Bank, xalqaro mijozlar uchun esa Visa, Mastercard va Stripe xavfsiz to'lov tizimlari mavjud.",
    },
  ];

  return (
    <div className="min-h-screen flex flex-col bg-white dark:bg-slate-950 text-slate-800 dark:text-slate-100 transition-colors">
      <Navbar />

      {/* Hero Section */}
      <section className="relative overflow-hidden pt-12 pb-20 lg:pt-20 lg:pb-32 bg-gradient-to-b from-indigo-50/50 via-white to-slate-50 dark:from-slate-900/60 dark:via-slate-950 dark:to-slate-950">
        {/* Playful background decorative blurs */}
        <div className="absolute top-1/4 left-1/2 -translate-x-1/2 -translate-y-1/2 w-96 h-96 bg-pink-400/20 dark:bg-pink-600/10 rounded-full blur-3xl pointer-events-none" />
        <div className="absolute top-1/3 left-10 w-72 h-72 bg-amber-400/20 dark:bg-amber-600/10 rounded-full blur-3xl pointer-events-none" />
        <div className="absolute top-1/3 right-10 w-80 h-80 bg-indigo-500/20 dark:bg-indigo-600/10 rounded-full blur-3xl pointer-events-none" />

        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8 relative z-10">
          <div className="text-center max-w-3xl mx-auto space-y-6">
            {/* Top pill badge */}
            <div className="inline-flex items-center gap-2 px-4 py-1.5 rounded-full bg-indigo-100 dark:bg-indigo-950/80 border border-indigo-200 dark:border-indigo-800 text-indigo-700 dark:text-indigo-300 text-xs sm:text-sm font-bold shadow-sm">
              <Sparkles className="w-4 h-4 text-amber-500 animate-spin" />
              <span>{t('hero_badge')}</span>
            </div>

            {/* Headline */}
            <h1 className="text-4xl sm:text-5xl lg:text-6xl font-black tracking-tight leading-[1.15] text-slate-900 dark:text-white">
              Bolalar uchun quvnoq{' '}
              <span className="bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 bg-clip-text text-transparent">
                musiqiy multfilmlarni
              </span>{' '}
              daqiqalarda yarating!
            </h1>

            {/* Subtitle */}
            <p className="text-lg sm:text-xl text-slate-600 dark:text-slate-300 leading-relaxed font-normal max-w-2xl mx-auto">
              {t('hero_desc')}
            </p>

            {/* CTA Buttons */}
            <div className="flex flex-col sm:flex-row items-center justify-center gap-4 pt-4">
              <Link
                to="/signup"
                className="w-full sm:w-auto flex items-center justify-center gap-2 px-8 py-4 rounded-2xl text-base font-extrabold bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white shadow-xl shadow-pink-500/25 hover:opacity-95 hover:scale-[1.02] active:scale-[0.98] transition-all"
              >
                <span>{t('hero_cta')}</span>
                <ArrowRight className="w-5 h-5" />
              </Link>
              <a
                href="#samples"
                className="w-full sm:w-auto flex items-center justify-center gap-2 px-8 py-4 rounded-2xl text-base font-bold bg-white dark:bg-slate-900 text-slate-800 dark:text-slate-200 border border-slate-200 dark:border-slate-800 hover:bg-slate-50 dark:hover:bg-slate-800/80 shadow-sm transition-all"
              >
                <Play className="w-4 h-4 text-indigo-600 fill-indigo-600" />
                <span>{t('hero_demo_btn')}</span>
              </a>
            </div>

            {/* Trust Badges */}
            <div className="pt-6 flex flex-wrap items-center justify-center gap-6 text-xs font-semibold text-slate-500 dark:text-slate-400">
              <div className="flex items-center gap-1.5">
                <CheckCircle2 className="w-4 h-4 text-emerald-500" />
                <span>Kredit karta talab etilmaydi</span>
              </div>
              <div className="flex items-center gap-1.5">
                <ShieldCheck className="w-4 h-4 text-emerald-500" />
                <span>COPPA Xavfsiz</span>
              </div>
              <div className="flex items-center gap-1.5">
                <Youtube className="w-4 h-4 text-red-500" />
                <span>YouTube 1-bosishda yuklash</span>
              </div>
            </div>
          </div>

          {/* Animated Hero Showcase Mockup */}
          <div className="mt-14 max-w-4xl mx-auto rounded-3xl p-3 bg-gradient-to-b from-slate-200 to-slate-300 dark:from-slate-800 dark:to-slate-900 shadow-2xl">
            <div className="bg-slate-950 rounded-2xl overflow-hidden aspect-video relative flex flex-col justify-between p-6 border border-slate-800">
              {/* Fake video top bar */}
              <div className="flex items-center justify-between z-10">
                <div className="flex items-center gap-2">
                  <span className="w-3 h-3 rounded-full bg-red-500" />
                  <span className="w-3 h-3 rounded-full bg-yellow-500" />
                  <span className="w-3 h-3 rounded-full bg-green-500" />
                  <span className="ml-2 text-xs font-bold text-slate-400">
                    KidsToon Studio AI Engine v2.0
                  </span>
                </div>
                <div className="flex items-center gap-2">
                  <span className="px-2.5 py-1 rounded-md bg-pink-500/20 text-pink-400 border border-pink-500/30 text-xs font-bold">
                    16:9 Ultra HD
                  </span>
                  <span className="px-2.5 py-1 rounded-md bg-indigo-500/20 text-indigo-400 border border-indigo-500/30 text-xs font-bold">
                    O'zbekcha Ovoz
                  </span>
                </div>
              </div>

              {/* Central Video Mock Visual */}
              <div className="my-auto text-center space-y-3 z-10">
                <div className="w-20 h-20 mx-auto rounded-full bg-gradient-to-tr from-amber-400 to-pink-500 flex items-center justify-center text-white shadow-lg shadow-pink-500/30 cursor-pointer hover:scale-110 transition-transform">
                  <Play className="w-8 h-8 fill-white translate-x-0.5" />
                </div>
                <h3 className="text-xl sm:text-2xl font-black text-white">
                  "Quvnoq Qushcha va Bahor Nafasi"
                </h3>
                <p className="text-xs sm:text-sm text-slate-400 max-w-md mx-auto">
                  Ssenariy va musiqa: KidsToon AI • Qahramonlar: Doimiy (Consistent) • Xavfsizlik: 100% bolalar uchun
                </p>
              </div>

              {/* Fake bottom video progress */}
              <div className="space-y-2 z-10">
                <div className="w-full bg-slate-800 h-2 rounded-full overflow-hidden">
                  <div className="bg-gradient-to-r from-amber-400 via-pink-500 to-indigo-600 h-full w-2/3" />
                </div>
                <div className="flex justify-between text-[11px] font-mono text-slate-400">
                  <span>01:42</span>
                  <span className="flex items-center gap-1 text-emerald-400 font-bold">
                    <CheckCircle2 className="w-3 h-3" /> Ready to publish
                  </span>
                  <span>02:30</span>
                </div>
              </div>

              {/* Background cartoon glow */}
              <div className="absolute inset-0 bg-gradient-to-tr from-indigo-950/80 via-slate-900/60 to-purple-950/80" />
            </div>
          </div>

          {/* Numbers / Stats Bar */}
          <div className="mt-16 grid grid-cols-2 lg:grid-cols-4 gap-6 max-w-5xl mx-auto">
            <div className="p-6 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-center shadow-sm">
              <div className="text-3xl sm:text-4xl font-black bg-gradient-to-r from-indigo-600 to-pink-600 bg-clip-text text-transparent">
                15,000+
              </div>
              <div className="text-xs sm:text-sm font-semibold text-slate-500 mt-1">
                Yaratilgan multfilmlar
              </div>
            </div>

            <div className="p-6 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-center shadow-sm">
              <div className="text-3xl sm:text-4xl font-black bg-gradient-to-r from-pink-600 to-amber-500 bg-clip-text text-transparent">
                99.8%
              </div>
              <div className="text-xs sm:text-sm font-semibold text-slate-500 mt-1">
                COPPA Bolalar xavfsizligi
              </div>
            </div>

            <div className="p-6 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-center shadow-sm">
              <div className="text-3xl sm:text-4xl font-black bg-gradient-to-r from-amber-500 to-emerald-500 bg-clip-text text-transparent">
                3 Til
              </div>
              <div className="text-xs sm:text-sm font-semibold text-slate-500 mt-1">
                O'zbek, Rus, Ingliz
              </div>
            </div>

            <div className="p-6 rounded-2xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 text-center shadow-sm">
              <div className="text-3xl sm:text-4xl font-black bg-gradient-to-r from-emerald-500 to-indigo-600 bg-clip-text text-transparent">
                4.9 / 5
              </div>
              <div className="text-xs sm:text-sm font-semibold text-slate-500 mt-1">
                Ijodkorlar bahosi
              </div>
            </div>
          </div>
        </div>
      </section>

      {/* How it Works Section */}
      <section id="how-it-works" className="py-20 bg-slate-50 dark:bg-slate-900/50 border-t border-slate-200/80 dark:border-slate-800">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center max-w-2xl mx-auto mb-16">
            <h2 className="text-xs font-bold uppercase tracking-wider text-indigo-600 dark:text-indigo-400 mb-2">
              Oddiy va Tezkorgina
            </h2>
            <h3 className="text-3xl sm:text-4xl font-black tracking-tight text-slate-900 dark:text-white">
              {t('how_title')}
            </h3>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-8 relative">
            {/* Step 1 */}
            <div className="p-8 rounded-3xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-md transition-shadow relative">
              <div className="w-14 h-14 rounded-2xl bg-amber-100 dark:bg-amber-950/80 text-amber-600 dark:text-amber-400 flex items-center justify-center font-black text-2xl mb-6">
                1
              </div>
              <h4 className="text-xl font-bold text-slate-900 dark:text-white mb-2">
                {t('how_step1')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('how_step1_desc')}
              </p>
            </div>

            {/* Step 2 */}
            <div className="p-8 rounded-3xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-md transition-shadow relative">
              <div className="w-14 h-14 rounded-2xl bg-pink-100 dark:bg-pink-950/80 text-pink-600 dark:text-pink-400 flex items-center justify-center font-black text-2xl mb-6">
                2
              </div>
              <h4 className="text-xl font-bold text-slate-900 dark:text-white mb-2">
                {t('how_step2')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('how_step2_desc')}
              </p>
            </div>

            {/* Step 3 */}
            <div className="p-8 rounded-3xl bg-white dark:bg-slate-900 border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-md transition-shadow relative">
              <div className="w-14 h-14 rounded-2xl bg-indigo-100 dark:bg-indigo-950/80 text-indigo-600 dark:text-indigo-400 flex items-center justify-center font-black text-2xl mb-6">
                3
              </div>
              <h4 className="text-xl font-bold text-slate-900 dark:text-white mb-2">
                {t('how_step3')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('how_step3_desc')}
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Features Grid */}
      <section className="py-20 bg-white dark:bg-slate-950">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center max-w-2xl mx-auto mb-16">
            <h2 className="text-xs font-bold uppercase tracking-wider text-pink-600 dark:text-pink-400 mb-2">
              Afzalliklar
            </h2>
            <h3 className="text-3xl sm:text-4xl font-black tracking-tight text-slate-900 dark:text-white">
              {t('features_title')}
            </h3>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-3 gap-8">
            <div className="p-8 rounded-3xl bg-slate-50 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="w-12 h-12 rounded-2xl bg-indigo-100 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 flex items-center justify-center">
                <Globe2 className="w-6 h-6" />
              </div>
              <h4 className="text-lg font-bold text-slate-900 dark:text-white">
                {t('feat_1_title')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('feat_1_desc')}
              </p>
            </div>

            <div className="p-8 rounded-3xl bg-slate-50 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="w-12 h-12 rounded-2xl bg-amber-100 dark:bg-amber-950 text-amber-600 dark:text-amber-400 flex items-center justify-center">
                <Users className="w-6 h-6" />
              </div>
              <h4 className="text-lg font-bold text-slate-900 dark:text-white">
                {t('feat_2_title')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('feat_2_desc')}
              </p>
            </div>

            <div className="p-8 rounded-3xl bg-slate-50 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="w-12 h-12 rounded-2xl bg-pink-100 dark:bg-pink-950 text-pink-600 dark:text-pink-400 flex items-center justify-center">
                <Music className="w-6 h-6" />
              </div>
              <h4 className="text-lg font-bold text-slate-900 dark:text-white">
                {t('feat_3_title')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('feat_3_desc')}
              </p>
            </div>

            <div className="p-8 rounded-3xl bg-slate-50 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="w-12 h-12 rounded-2xl bg-red-100 dark:bg-red-950 text-red-600 dark:text-red-400 flex items-center justify-center">
                <Youtube className="w-6 h-6" />
              </div>
              <h4 className="text-lg font-bold text-slate-900 dark:text-white">
                {t('feat_4_title')}
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                {t('feat_4_desc')}
              </p>
            </div>

            <div className="p-8 rounded-3xl bg-slate-50 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="w-12 h-12 rounded-2xl bg-emerald-100 dark:bg-emerald-950 text-emerald-600 dark:text-emerald-400 flex items-center justify-center">
                <Film className="w-6 h-6" />
              </div>
              <h4 className="text-lg font-bold text-slate-900 dark:text-white">
                16:9 va 9:16 Shorts
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                Bitta tugma bilan uzun formatli YouTube video yoki qisqa vertikal YouTube Shorts va Reels videolarini generatsiya qiling.
              </p>
            </div>

            <div className="p-8 rounded-3xl bg-slate-50 dark:bg-slate-900/60 border border-slate-200 dark:border-slate-800 space-y-4">
              <div className="w-12 h-12 rounded-2xl bg-purple-100 dark:bg-purple-950 text-purple-600 dark:text-purple-400 flex items-center justify-center">
                <Zap className="w-6 h-6" />
              </div>
              <h4 className="text-lg font-bold text-slate-900 dark:text-white">
                Sahnalarni alohida qayta yaratish
              </h4>
              <p className="text-sm text-slate-600 dark:text-slate-400 leading-relaxed">
                Agar biror sahna yoqmasa, butun videoni qayta render qilmasdan, faqatgina o'sha kadrni tejamkorlik bilan qayta yaratish imkoniyati.
              </p>
            </div>
          </div>
        </div>
      </section>

      {/* Samples Showcase */}
      <section id="samples" className="py-20 bg-slate-50 dark:bg-slate-900/50 border-t border-slate-200/80 dark:border-slate-800">
        <div className="max-w-7xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="flex flex-col sm:flex-row sm:items-end justify-between mb-12">
            <div>
              <h2 className="text-xs font-bold uppercase tracking-wider text-indigo-600 dark:text-indigo-400 mb-2">
                Namunalar
              </h2>
              <h3 className="text-3xl font-black text-slate-900 dark:text-white">
                KidsToon Studio da yaratilgan multfilmlar
              </h3>
            </div>
            <Link
              to="/examples"
              className="mt-4 sm:mt-0 inline-flex items-center gap-1.5 text-sm font-bold text-indigo-600 dark:text-indigo-400 hover:underline"
            >
              <span>Barcha namunalarni ko'rish</span>
              <ArrowRight className="w-4 h-4" />
            </Link>
          </div>

          <div className="grid grid-cols-1 md:grid-cols-3 gap-8">
            {sampleVideos.map((sample, idx) => (
              <div
                key={idx}
                className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-lg transition-all group"
              >
                <div
                  className={`h-48 bg-gradient-to-tr ${sample.gradient} relative p-6 flex flex-col justify-between text-white overflow-hidden`}
                >
                  <div className="flex items-center justify-between">
                    <span className="px-2.5 py-1 rounded-full bg-black/30 backdrop-blur-sm text-xs font-bold">
                      {sample.category}
                    </span>
                    <span className="px-2.5 py-1 rounded-full bg-black/30 backdrop-blur-sm text-xs font-mono">
                      {sample.format}
                    </span>
                  </div>

                  <div className="w-12 h-12 rounded-full bg-white/20 backdrop-blur-sm flex items-center justify-center mx-auto group-hover:scale-110 group-hover:bg-white text-white group-hover:text-slate-900 transition-all shadow-md">
                    <Play className="w-5 h-5 fill-current translate-x-0.5" />
                  </div>

                  <div className="text-xs font-semibold text-white/90">
                    Yosh toifasi: {sample.age}
                  </div>
                </div>

                <div className="p-6 space-y-2">
                  <h4 className="font-extrabold text-base text-slate-900 dark:text-white group-hover:text-indigo-600 dark:group-hover:text-indigo-400 transition-colors">
                    {sample.title}
                  </h4>
                  <p className="text-xs text-slate-600 dark:text-slate-400 leading-relaxed">
                    {sample.description}
                  </p>
                </div>
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* FAQ Accordion */}
      <section className="py-20 bg-white dark:bg-slate-950 border-t border-slate-200/80 dark:border-slate-800">
        <div className="max-w-4xl mx-auto px-4 sm:px-6 lg:px-8">
          <div className="text-center mb-16">
            <h2 className="text-xs font-bold uppercase tracking-wider text-indigo-600 dark:text-indigo-400 mb-2">
              Savol-Javoblar
            </h2>
            <h3 className="text-3xl font-black text-slate-900 dark:text-white">
              {t('faq_title')}
            </h3>
          </div>

          <div className="space-y-4">
            {faqs.map((faq, idx) => (
              <div
                key={idx}
                className="rounded-2xl border border-slate-200 dark:border-slate-800 overflow-hidden bg-slate-50/50 dark:bg-slate-900/40"
              >
                <button
                  onClick={() => toggleFaq(idx)}
                  className="w-full p-6 text-left flex items-center justify-between gap-4 font-bold text-slate-900 dark:text-white hover:text-indigo-600 dark:hover:text-indigo-400 transition-colors"
                >
                  <span className="text-base">{faq.q}</span>
                  {activeFaq === idx ? (
                    <ChevronUp className="w-5 h-5 flex-shrink-0 text-indigo-600" />
                  ) : (
                    <ChevronDown className="w-5 h-5 flex-shrink-0 text-slate-400" />
                  )}
                </button>
                {activeFaq === idx && (
                  <div className="px-6 pb-6 text-sm text-slate-600 dark:text-slate-400 leading-relaxed border-t border-slate-200/50 dark:border-slate-800/50 pt-4">
                    {faq.a}
                  </div>
                )}
              </div>
            ))}
          </div>
        </div>
      </section>

      {/* Final High-Conversion CTA Banner */}
      <section className="py-20 bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white relative overflow-hidden">
        <div className="max-w-5xl mx-auto px-4 sm:px-6 lg:px-8 text-center space-y-6 relative z-10">
          <h2 className="text-3xl sm:text-5xl font-black tracking-tight">
            Farzandlaringiz va tomoshabinlaringiz uchun sehrli dunyo yarating!
          </h2>
          <p className="text-base sm:text-lg text-white/90 max-w-2xl mx-auto">
            Hech qanday murakkab montaj dasturlarisisiz, bir necha daqiqada professional multfilm studiyasiga ega bo'ling.
          </p>
          <div className="pt-4">
            <Link
              to="/signup"
              className="inline-flex items-center gap-2 px-8 py-4 rounded-2xl bg-white text-slate-900 font-extrabold text-base shadow-2xl hover:bg-slate-100 hover:scale-105 active:scale-95 transition-all"
            >
              <span>Hoziroq bepul boshlang</span>
              <ArrowRight className="w-5 h-5 text-indigo-600" />
            </Link>
          </div>
        </div>
      </section>

      <Footer />
    </div>
  );
};
