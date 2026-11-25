import React, { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import {
  Film,
  Search,
  Filter,
  Play,
  Download,
  Share2,
  Trash2,
  PlusCircle,
  ExternalLink,
  CheckCircle2,
  Clock,
  RotateCw,
} from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';

export const VideosPage: React.FC = () => {
  const navigate = useNavigate();
  const [search, setSearch] = useState('');
  const [filterFormat, setFilterFormat] = useState('all');

  const videos = [
    {
      id: "9b1deb4d-3b7d-4bad-9bdd-2b0d7b3dcb6d",
      title: "Sehrli Ayiqcha va Yangi Yil Ertagi",
      format: "16:9",
      duration: "02:15",
      channel: "Bolajon TV",
      status: "COMPLETED",
      views: "1,420",
      createdAt: "2026-03-01",
      gradient: "from-amber-400 to-orange-500",
    },
    {
      id: "7c2dfa3e-1a2b-4c3d-8e4f-5a6b7c8d9e0f",
      title: "Alifbo Qo'shig'i - Harflar Dunyosi",
      format: "9:16",
      duration: "00:58",
      channel: "KidsToon Shorts",
      status: "RUNNING",
      views: "-",
      createdAt: "2026-03-01",
      gradient: "from-indigo-500 to-purple-600",
    },
    {
      id: "3e5a7b9c-2d4f-6a8b-0c1d-3e5f7a9b1c3d",
      title: "Kichik Parovozik va Tog'lar Sayri",
      format: "16:9",
      duration: "02:40",
      channel: "Bolajon TV",
      status: "COMPLETED",
      views: "8,950",
      createdAt: "2026-02-28",
      gradient: "from-sky-400 to-blue-600",
    },
    {
      id: "2a1b3c4d-5e6f-7a8b-9c0d-1e2f3a4b5c6d",
      title: "Dono Qushcha va O'rmon Do'stlari",
      format: "16:9",
      duration: "01:50",
      channel: "Bolajon TV",
      status: "COMPLETED",
      views: "4,200",
      createdAt: "2026-02-25",
      gradient: "from-emerald-400 to-teal-600",
    },
  ];

  const filtered = videos.filter((v) => {
    if (filterFormat !== 'all' && v.format !== filterFormat) return false;
    if (search.trim() !== '') {
      return v.title.toLowerCase().includes(search.toLowerCase());
    }
    return true;
  });

  return (
    <AppLayout>
      <div className="space-y-6">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              Videolar kutubxonasi
            </h1>
            <p className="text-xs text-slate-500">
              Yaratilgan va e'lon qilingan barcha multfilmlar
            </p>
          </div>

          <Link
            to="/app/create"
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-indigo-600 text-white font-bold text-xs shadow hover:bg-indigo-700 transition-colors"
          >
            <PlusCircle className="w-4 h-4" />
            <span>Yangi multfilm yaratish</span>
          </Link>
        </div>

        {/* Filters and search */}
        <div className="bg-white dark:bg-slate-900 rounded-2xl p-4 border border-slate-200 dark:border-slate-800 shadow-sm flex flex-wrap items-center justify-between gap-4">
          <div className="relative flex-1 max-w-sm">
            <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2 pointer-events-none" />
            <input
              type="text"
              placeholder="Nom bo'yicha qidirish..."
              value={search}
              onChange={(e) => setSearch(e.target.value)}
              className="w-full pl-10 pr-4 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:outline-none focus:ring-2 focus:ring-indigo-500"
            />
          </div>

          <div className="flex items-center gap-3">
            <select
              value={filterFormat}
              onChange={(e) => setFilterFormat(e.target.value)}
              className="text-xs font-semibold px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-slate-700 dark:text-slate-300 cursor-pointer"
            >
              <option value="all">Barcha formatlar</option>
              <option value="16:9">16:9 Landscape</option>
              <option value="9:16">9:16 Shorts</option>
            </select>
          </div>
        </div>

        {/* Videos Grid */}
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-6">
          {filtered.map((video) => (
            <div
              key={video.id}
              className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm hover:shadow-md transition-all flex flex-col justify-between"
            >
              <div>
                <div
                  onClick={() => navigate(`/app/jobs/${video.id}`)}
                  className={`h-40 bg-gradient-to-tr ${video.gradient} p-4 relative flex flex-col justify-between text-white cursor-pointer group overflow-hidden`}
                >
                  <div className="flex justify-between items-center text-xs">
                    <span className="px-2 py-0.5 rounded-md bg-black/40 backdrop-blur-sm font-mono font-bold">
                      {video.format}
                    </span>
                    <span className="px-2 py-0.5 rounded-md bg-black/40 backdrop-blur-sm font-bold">
                      {video.duration}
                    </span>
                  </div>

                  <div className="w-12 h-12 rounded-full bg-white/20 backdrop-blur-sm flex items-center justify-center mx-auto text-white group-hover:scale-110 group-hover:bg-white group-hover:text-slate-900 transition-all shadow-md">
                    <Play className="w-5 h-5 fill-current translate-x-0.5" />
                  </div>

                  <div className="text-[11px] font-semibold text-white/90">
                    Kanal: {video.channel}
                  </div>
                </div>

                <div className="p-4 space-y-1">
                  <h3
                    onClick={() => navigate(`/app/jobs/${video.id}`)}
                    className="font-bold text-sm text-slate-900 dark:text-white cursor-pointer hover:text-indigo-600 dark:hover:text-indigo-400 transition-colors line-clamp-1"
                  >
                    {video.title}
                  </h3>
                  <div className="flex items-center justify-between text-[11px] text-slate-400 pt-1">
                    <span>{video.createdAt}</span>
                    {video.status === 'COMPLETED' ? (
                      <span className="text-emerald-500 font-bold flex items-center gap-1">
                        <CheckCircle2 className="w-3 h-3" /> E'lon qilingan
                      </span>
                    ) : (
                      <span className="text-indigo-500 font-bold flex items-center gap-1">
                        <RotateCw className="w-3 h-3 animate-spin" /> Renderda
                      </span>
                    )}
                  </div>
                </div>
              </div>

              <div className="p-3 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between text-xs">
                <Link
                  to={`/app/jobs/${video.id}`}
                  className="font-bold text-indigo-600 dark:text-indigo-400 hover:underline"
                >
                  Tafsilotlar
                </Link>
                <div className="flex items-center gap-1">
                  <button
                    onClick={() => navigate(`/app/jobs/${video.id}`)}
                    className="p-1.5 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                    title="Yuklab olish"
                  >
                    <Download className="w-3.5 h-3.5" />
                  </button>
                  <button
                    onClick={() => navigate(`/app/create`)}
                    className="p-1.5 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                    title="Boshqa kanalga re-publish"
                  >
                    <Share2 className="w-3.5 h-3.5" />
                  </button>
                </div>
              </div>
            </div>
          ))}
        </div>
      </div>
    </AppLayout>
  );
};
