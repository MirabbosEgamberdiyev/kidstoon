import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Sparkles,
  PlusCircle,
  Film,
  Youtube,
  CreditCard,
  CheckCircle2,
  Clock,
  AlertCircle,
  ArrowRight,
  TrendingUp,
  ShieldCheck,
  Play,
  RotateCw,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';
import { useAuth } from '../../context/AuthContext';

export const DashboardPage: React.FC = () => {
  const { user, activeTenant } = useAuth();
  const navigate = useNavigate();

  // Onboarding steps completion
  const onboardingSteps = [
    { id: 1, title: "Elektron pochtani tasdiqlash", done: user?.emailVerified ?? true, link: "/app/settings" },
    { id: 2, title: "YouTube kanalini ulash", done: true, link: "/app/channels" },
    { id: 3, title: "Birinchi multfilmni yaratish", done: true, link: "/app/create" },
    { id: 4, title: "2FA ikki bosqichli himoyani yoqish", done: user?.mfaEnabled ?? false, link: "/app/settings" },
  ];

  const completedStepsCount = onboardingSteps.filter((s) => s.done).length;

  // Mock recent jobs
  const [recentJobs] = useState([
    {
      id: "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
      title: "Sehrli Ayiqcha va Yangi Yil Ertagi",
      format: "16:9 Landscape",
      status: "COMPLETED",
      progress: 100,
      channel: "Bolajon TV",
      createdAt: "Bugun, 14:20",
    },
    {
      id: "7c2dfa3e-1a2b-4c3d-8e4f-5a6b7c8d9e0f",
      title: "Alifbo Qo'shig'i - Harflar Dunyosi",
      format: "9:16 Shorts",
      status: "RUNNING",
      progress: 68,
      channel: "KidsToon Shorts",
      createdAt: "Bugun, 16:05",
    },
    {
      id: "3e5a7b9c-2d4f-6a8b-0c1d-3e5f7a9b1c3d",
      title: "Kichik Parovozik va Tog'lar Sayri",
      format: "16:9 Landscape",
      status: "SCRIPT_READY",
      progress: 30,
      channel: "Bolajon TV",
      createdAt: "Kecha, 19:40",
    },
  ]);

  const getStatusBadge = (status: string) => {
    switch (status) {
      case 'COMPLETED':
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-emerald-100 dark:bg-emerald-950 text-emerald-700 dark:text-emerald-400 flex items-center gap-1">
            <CheckCircle2 className="w-3 h-3" /> Tayyor
          </span>
        );
      case 'RUNNING':
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-indigo-100 dark:bg-indigo-950 text-indigo-700 dark:text-indigo-400 flex items-center gap-1 animate-pulse">
            <RotateCw className="w-3 h-3 animate-spin" /> Render qilinmoqda
          </span>
        );
      case 'SCRIPT_READY':
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-amber-100 dark:bg-amber-950 text-amber-700 dark:text-amber-400 flex items-center gap-1">
            <Clock className="w-3 h-3" /> Ssenariy kutmoqda
          </span>
        );
      default:
        return (
          <span className="px-2.5 py-1 rounded-full text-xs font-bold bg-slate-100 dark:bg-slate-800 text-slate-600 dark:text-slate-400">
            {status}
          </span>
        );
    }
  };

  return (
    <AppLayout>
      <div className="space-y-8">
        {/* Onboarding Checklist Card */}
        {completedStepsCount < onboardingSteps.length && (
          <div className="bg-gradient-to-r from-indigo-500 via-purple-600 to-pink-500 rounded-3xl p-6 sm:p-8 text-white shadow-xl">
            <div className="max-w-2xl space-y-3">
              <div className="inline-flex items-center gap-1.5 px-3 py-1 rounded-full bg-white/20 backdrop-blur-md text-xs font-bold">
                <Sparkles className="w-3.5 h-3.5 text-amber-300" />
                <span>Boshlash ko'rsatmalari ({completedStepsCount}/{onboardingSteps.length})</span>
              </div>
              <h2 className="text-xl sm:text-2xl font-black">
                KidsToon Studio ga xush kelibsiz, {user?.displayName}!
              </h2>
              <p className="text-xs sm:text-sm text-white/90">
                To'liq funksional animatsiya studiyasini ishga tushirish uchun quyidagi qadamlarni yakunlang:
              </p>

              <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 pt-2">
                {onboardingSteps.map((step) => (
                  <Link
                    key={step.id}
                    to={step.link}
                    className={`flex items-center justify-between p-3 rounded-2xl backdrop-blur-sm transition-all ${
                      step.done
                        ? 'bg-white/20 text-white line-through opacity-80'
                        : 'bg-white text-slate-900 font-bold hover:scale-[1.02] shadow-md'
                    }`}
                  >
                    <div className="flex items-center gap-2 text-xs">
                      <CheckCircle2
                        className={`w-4 h-4 ${step.done ? 'text-emerald-300' : 'text-indigo-600'}`}
                      />
                      <span>{step.title}</span>
                    </div>
                    {!step.done && <ArrowRight className="w-3.5 h-3.5 text-indigo-600" />}
                  </Link>
                ))}
              </div>
            </div>
          </div>
        )}

        {/* Quick Metrics Bar */}
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-6">
          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">
                Mavjud kreditlar
              </div>
              <div className="text-2xl sm:text-3xl font-black text-indigo-600 dark:text-indigo-400 mt-1">
                300
              </div>
              <div className="text-[11px] text-slate-500 mt-1">
                ~7-10 ta yangi video uchun
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 flex items-center justify-center">
              <CreditCard className="w-6 h-6" />
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">
                Jarayondagi videolar
              </div>
              <div className="text-2xl sm:text-3xl font-black text-pink-600 dark:text-pink-400 mt-1">
                1
              </div>
              <div className="text-[11px] text-slate-500 mt-1">
                Render navbatida
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-pink-50 dark:bg-pink-950 text-pink-600 dark:text-pink-400 flex items-center justify-center">
              <Film className="w-6 h-6" />
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">
                Bu oy e'lon qilindi
              </div>
              <div className="text-2xl sm:text-3xl font-black text-emerald-600 dark:text-emerald-400 mt-1">
                12
              </div>
              <div className="text-[11px] text-emerald-500 font-semibold mt-1 flex items-center gap-0.5">
                <TrendingUp className="w-3 h-3" /> +4 ta o'tgan haftadan
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-emerald-50 dark:bg-emerald-950 text-emerald-600 dark:text-emerald-400 flex items-center justify-center">
              <Youtube className="w-6 h-6" />
            </div>
          </div>

          <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 border border-slate-200 dark:border-slate-800 shadow-sm flex items-center justify-between">
            <div>
              <div className="text-xs font-bold text-slate-400 uppercase tracking-wider">
                Ulangan Kanallar
              </div>
              <div className="text-2xl sm:text-3xl font-black text-amber-500 mt-1">
                2 ta
              </div>
              <div className="text-[11px] text-slate-500 mt-1">
                Kvota: 10/10 yuklash mavjud
              </div>
            </div>
            <div className="w-12 h-12 rounded-2xl bg-amber-50 dark:bg-amber-950 text-amber-500 flex items-center justify-center">
              <ShieldCheck className="w-6 h-6" />
            </div>
          </div>
        </div>

        {/* Quick Launch & Create Banner */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl p-8 border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col md:flex-row items-center justify-between gap-6">
          <div className="space-y-2 text-center md:text-left">
            <h3 className="text-xl font-black text-slate-900 dark:text-white">
              Yangi multfilm yaratishga tayyormisiz?
            </h3>
            <p className="text-xs sm:text-sm text-slate-500 max-w-xl">
              G'oyangizni kiriting, AI sehrli ssenariy yozib, qahramonlarni chizadi va yoqimli musiqa bilan video yaratib beradi.
            </p>
          </div>
          <Link
            to="/app/create"
            className="flex items-center gap-2 px-8 py-3.5 rounded-2xl bg-gradient-to-r from-indigo-600 via-pink-600 to-amber-500 text-white font-extrabold text-sm shadow-lg shadow-pink-500/25 hover:scale-105 active:scale-95 transition-all flex-shrink-0"
          >
            <PlusCircle className="w-5 h-5" />
            <span>Multfilm yaratish</span>
          </Link>
        </div>

        {/* Recent Jobs Table */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm overflow-hidden">
          <div className="p-6 border-b border-slate-100 dark:border-slate-800 flex items-center justify-between">
            <h3 className="font-extrabold text-base text-slate-900 dark:text-white">
              So'nggi vazifalar (Jobs)
            </h3>
            <Link
              to="/app/videos"
              className="text-xs font-bold text-indigo-600 dark:text-indigo-400 hover:underline flex items-center gap-1"
            >
              <span>Barchasini ko'rish</span>
              <ArrowRight className="w-3.5 h-3.5" />
            </Link>
          </div>

          <div className="divide-y divide-slate-100 dark:divide-slate-800">
            {recentJobs.map((job) => (
              <div
                key={job.id}
                onClick={() => navigate(`/app/jobs/${job.id}`)}
                className="p-6 flex flex-col sm:flex-row sm:items-center justify-between gap-4 hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors cursor-pointer"
              >
                <div className="flex items-start gap-4">
                  <div className="w-12 h-12 rounded-2xl bg-gradient-to-tr from-amber-400 to-pink-500 flex items-center justify-center text-white flex-shrink-0 shadow-sm">
                    <Play className="w-5 h-5 fill-white translate-x-0.5" />
                  </div>
                  <div>
                    <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                      {job.title}
                    </h4>
                    <div className="flex flex-wrap items-center gap-3 text-xs text-slate-400 mt-1">
                      <span>{job.format}</span>
                      <span>•</span>
                      <span>Kanal: {job.channel}</span>
                      <span>•</span>
                      <span>{job.createdAt}</span>
                    </div>
                  </div>
                </div>

                <div className="flex items-center gap-4">
                  {getStatusBadge(job.status)}
                  <ArrowRight className="w-4 h-4 text-slate-400 hidden sm:block" />
                </div>
              </div>
            ))}
          </div>
        </div>
      </div>
    </AppLayout>
  );
};
