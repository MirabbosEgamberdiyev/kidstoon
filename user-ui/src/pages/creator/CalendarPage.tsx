import React, { useState } from 'react';
import { Calendar as CalendarIcon, Clock, Film, Youtube, Plus, ArrowRight } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';

export const CalendarPage: React.FC = () => {
  const [selectedDay, setSelectedDay] = useState<number>(3); // Wednesday

  const days = [
    { num: 1, name: "Dush", date: "2 Mart" },
    { num: 2, name: "Sesh", date: "3 Mart" },
    { num: 3, name: "Chor", date: "4 Mart" },
    { num: 4, name: "Pay", date: "5 Mart" },
    { num: 5, name: "Jum", date: "6 Mart" },
    { num: 6, name: "Shan", date: "7 Mart" },
    { num: 7, name: "Yak", date: "8 Mart" },
  ];

  const scheduledItems = [
    {
      id: "sc-1",
      day: 3,
      time: "10:00",
      title: "Sehrli Ayiqcha - 4-qism",
      channel: "Bolajon TV",
      format: "16:9",
      gradient: "from-amber-400 to-orange-500",
    },
    {
      id: "sc-2",
      day: 3,
      time: "18:30",
      title: "Alifbo Qo'shig'i - B harfi",
      channel: "KidsToon Shorts",
      format: "9:16 Shorts",
      gradient: "from-indigo-500 to-purple-600",
    },
    {
      id: "sc-3",
      day: 5,
      time: "12:00",
      title: "Koptokcha va Do'stlar Sayri",
      channel: "Bolajon TV",
      format: "16:9",
      gradient: "from-pink-500 to-rose-600",
    },
  ];

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              E'lonlar taqvimi
            </h1>
            <p className="text-xs text-slate-500">
              Rejalashtirilgan videolarni kunlar bo'yicha ko'ring va vaqtini o'zgartiring
            </p>
          </div>
        </div>

        {/* Days Bar */}
        <div className="grid grid-cols-7 gap-2 bg-white dark:bg-slate-900 p-3 rounded-3xl border border-slate-200 dark:border-slate-800 shadow-sm">
          {days.map((d) => (
            <button
              key={d.num}
              onClick={() => setSelectedDay(d.num)}
              className={`p-3 rounded-2xl text-center transition-all ${
                selectedDay === d.num
                  ? 'bg-indigo-600 text-white shadow-md font-bold'
                  : 'hover:bg-slate-50 dark:hover:bg-slate-800 text-slate-700 dark:text-slate-300'
              }`}
            >
              <div className="text-[11px] uppercase tracking-wider">{d.name}</div>
              <div className="text-sm font-black mt-0.5">{d.date}</div>
            </button>
          ))}
        </div>

        {/* Schedule List for Selected Day */}
        <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 border border-slate-200 dark:border-slate-800 shadow-sm space-y-4">
          <div className="flex items-center justify-between border-b border-slate-100 dark:border-slate-800 pb-4">
            <h3 className="font-extrabold text-base text-slate-900 dark:text-white flex items-center gap-2">
              <CalendarIcon className="w-4 h-4 text-indigo-500" />
              <span>Tanlangan kun bo'yicha e'lonlar</span>
            </h3>
            <span className="text-xs text-slate-400">
              {scheduledItems.filter((i) => i.day === selectedDay).length} ta rejalashtirilgan
            </span>
          </div>

          <div className="space-y-3 pt-2">
            {scheduledItems.filter((i) => i.day === selectedDay).length === 0 ? (
              <div className="text-center py-10 text-xs text-slate-400">
                Ushbu kunga hech qanday video rejalashtirilmagan.
              </div>
            ) : (
              scheduledItems
                .filter((i) => i.day === selectedDay)
                .map((item) => (
                  <div
                    key={item.id}
                    className="p-4 rounded-2xl border border-slate-200 dark:border-slate-800 flex items-center justify-between gap-4 hover:bg-slate-50 dark:hover:bg-slate-800/40 transition-colors"
                  >
                    <div className="flex items-center gap-4">
                      <div className="flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-indigo-50 dark:bg-indigo-950 text-indigo-600 dark:text-indigo-400 text-xs font-bold font-mono">
                        <Clock className="w-3.5 h-3.5" />
                        <span>{item.time}</span>
                      </div>
                      <div>
                        <h4 className="font-bold text-sm text-slate-900 dark:text-white">
                          {item.title}
                        </h4>
                        <div className="text-xs text-slate-400 mt-0.5">
                          {item.channel} • {item.format}
                        </div>
                      </div>
                    </div>

                    <button
                      onClick={() => alert("E'lon vaqti yangilandi!")}
                      className="px-3 py-1.5 rounded-xl border border-slate-200 dark:border-slate-700 text-xs font-semibold text-slate-600 dark:text-slate-300 hover:bg-slate-100"
                    >
                      Vaqtni surish
                    </button>
                  </div>
                ))
            )}
          </div>
        </div>
      </div>
    </AppLayout>
  );
};
