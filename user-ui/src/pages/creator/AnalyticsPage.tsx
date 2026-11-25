import React from 'react';
import { BarChart3, TrendingUp, Eye, ThumbsUp, MessageSquare, AlertCircle, Youtube } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';

export const AnalyticsPage: React.FC = () => {
  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div>
          <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
            Statistika va Izohlar
          </h1>
          <p className="text-xs text-slate-500">
            YouTube kanallaringizdagi ko'rishlar, tomoshabinlar faolligi va auditoriya tahlili
          </p>
        </div>

        {/* Top Metrics Bar */}
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-6">
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm">
            <div className="flex items-center justify-between text-xs font-bold text-slate-400 uppercase">
              <span>Umumiy ko'rishlar</span>
              <Eye className="w-4 h-4 text-indigo-500" />
            </div>
            <div className="text-3xl font-black text-slate-900 dark:text-white mt-2">
              124,500
            </div>
            <div className="text-xs text-emerald-500 font-semibold mt-1 flex items-center gap-1">
              <TrendingUp className="w-3.5 h-3.5" /> +18.4% o'tgan haftaga nisbatan
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm">
            <div className="flex items-center justify-between text-xs font-bold text-slate-400 uppercase">
              <span>O'rtacha ushlab qolish</span>
              <TrendingUp className="w-4 h-4 text-pink-500" />
            </div>
            <div className="text-3xl font-black text-slate-900 dark:text-white mt-2">
              78.2%
            </div>
            <div className="text-xs text-slate-500 mt-1">
              Bolalar musiqiy videolari uchun yuqori ko'rsatkich
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm">
            <div className="flex items-center justify-between text-xs font-bold text-slate-400 uppercase">
              <span>Layklar soni</span>
              <ThumbsUp className="w-4 h-4 text-amber-500" />
            </div>
            <div className="text-3xl font-black text-slate-900 dark:text-white mt-2">
              14,280
            </div>
            <div className="text-xs text-emerald-500 font-semibold mt-1">
              98.6% ijobiy munosabat
            </div>
          </div>
        </div>

        {/* COPPA Notice for Comments */}
        <div className="p-6 rounded-3xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 text-xs text-amber-900 dark:text-amber-200 leading-relaxed space-y-1">
          <div className="font-bold flex items-center gap-2">
            <AlertCircle className="w-4 h-4 text-amber-600 dark:text-amber-400" />
            <span>COPPA Bolalar Xavfsizligi va YouTube Izohlari bo'yicha ma'lumot</span>
          </div>
          <p>
            AQSH Federal Savdo Komissiyasi (FTC) va YouTube qoidalariga muvofiq, "Made for Kids" sifatida e'lon qilingan videolarda YouTube platformasi tomonidan izohlar (comments) avtomatik tarzda o'chirib qo'yiladi. Ushbu qoida bolalar maxfiyligini begona shaxslardan asrash uchun joriy qilingan.
          </p>
        </div>
      </div>
    </AppLayout>
  );
};
