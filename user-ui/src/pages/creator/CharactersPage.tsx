import React, { useState } from 'react';
import { Users2, PlusCircle, Sparkles, Edit, Trash2, CheckCircle2 } from 'lucide-react';
import { AppLayout } from '../../layouts/AppLayout';

export const CharactersPage: React.FC = () => {
  const [characters, setCharacters] = useState([
    {
      id: "char-1",
      name: "Quvnoq Ayiqcha",
      series: "O'rmon Ertaklari",
      visualSeed: "seed_98234812",
      promptDescription: "Cute friendly cartoon brown bear, yellow vest, warm smile, Disney Pixar 3D render, consistent appearance.",
      episodesCount: 8,
      gradient: "from-amber-400 to-orange-500",
    },
    {
      id: "char-2",
      name: "Dono Qushcha",
      series: "Alifbo & Harflar",
      visualSeed: "seed_44129851",
      promptDescription: "Small blue robin bird with graduation cap, expressive big eyes, colorful wings, 3D animated character.",
      episodesCount: 12,
      gradient: "from-sky-400 to-indigo-600",
    },
    {
      id: "char-3",
      name: "Sehrli Koptokcha",
      series: "Kichkintoylar Dunyosi",
      visualSeed: "seed_77182903",
      promptDescription: "Bouncing smiling red and white ball with cartoon face and joyful personality, soft pastel studio lighting.",
      episodesCount: 5,
      gradient: "from-pink-400 to-rose-600",
    },
  ]);

  const [modalOpen, setModalOpen] = useState(false);
  const [newName, setNewName] = useState('');
  const [newSeries, setNewSeries] = useState('');
  const [newPrompt, setNewPrompt] = useState('');

  const handleAddCharacter = (e: React.FormEvent) => {
    e.preventDefault();
    if (!newName) return;
    setCharacters([
      ...characters,
      {
        id: "char-" + Date.now(),
        name: newName,
        series: newSeries || "Yangi Seriya",
        visualSeed: "seed_" + Math.floor(Math.random() * 100000000),
        promptDescription: newPrompt || "Cute animated cartoon character, 3D Pixar style.",
        episodesCount: 0,
        gradient: "from-indigo-400 to-pink-500",
      },
    ]);
    setModalOpen(false);
    setNewName('');
    setNewSeries('');
    setNewPrompt('');
  };

  return (
    <AppLayout>
      <div className="space-y-6 max-w-5xl mx-auto">
        <div className="flex flex-col sm:flex-row sm:items-center justify-between gap-4">
          <div>
            <h1 className="text-2xl sm:text-3xl font-black text-slate-900 dark:text-white">
              Qahramonlar va Seriyalar
            </h1>
            <p className="text-xs text-slate-500">
              Qahramonlarning tashqi ko'rinishini barcha multfilmlarda bir xil (Consistent) saqlab qoling
            </p>
          </div>

          <button
            onClick={() => setModalOpen(true)}
            className="flex items-center gap-2 px-5 py-2.5 rounded-2xl bg-indigo-600 hover:bg-indigo-700 text-white font-bold text-xs shadow transition-colors"
          >
            <PlusCircle className="w-4 h-4" />
            <span>Yangi qahramon yaratish</span>
          </button>
        </div>

        {/* Character Cards Grid */}
        <div className="grid grid-cols-1 md:grid-cols-3 gap-6">
          {characters.map((c) => (
            <div
              key={c.id}
              className="bg-white dark:bg-slate-900 rounded-3xl overflow-hidden border border-slate-200 dark:border-slate-800 shadow-sm flex flex-col justify-between"
            >
              <div>
                <div
                  className={`h-40 bg-gradient-to-tr ${c.gradient} p-4 flex flex-col justify-between text-white relative`}
                >
                  <div className="flex justify-between items-center text-xs">
                    <span className="px-2.5 py-0.5 rounded-full bg-black/40 backdrop-blur-sm font-semibold">
                      {c.series}
                    </span>
                    <span className="px-2 py-0.5 rounded-md bg-white/20 backdrop-blur-sm font-mono text-[10px]">
                      {c.visualSeed}
                    </span>
                  </div>
                  <h3 className="font-black text-xl">{c.name}</h3>
                </div>

                <div className="p-5 space-y-3">
                  <div>
                    <div className="text-[10px] uppercase font-bold text-slate-400">
                      Vizual tavsif (Prompt):
                    </div>
                    <p className="text-xs text-slate-600 dark:text-slate-400 mt-1 line-clamp-3 leading-relaxed">
                      "{c.promptDescription}"
                    </p>
                  </div>

                  <div className="text-xs font-semibold text-slate-500">
                    Ishtirok etgan multfilmlar: <strong className="text-slate-900 dark:text-white">{c.episodesCount} ta</strong>
                  </div>
                </div>
              </div>

              <div className="p-4 border-t border-slate-100 dark:border-slate-800 flex items-center justify-between text-xs">
                <span className="text-emerald-500 font-bold flex items-center gap-1">
                  <CheckCircle2 className="w-3.5 h-3.5" /> Faol model
                </span>
                <button
                  onClick={() => alert("Qahramon parametrlari tahrirlandi")}
                  className="p-1.5 text-slate-400 hover:text-slate-600 dark:hover:text-slate-200"
                >
                  <Edit className="w-3.5 h-3.5" />
                </button>
              </div>
            </div>
          ))}
        </div>

        {/* Modal: New Character */}
        {modalOpen && (
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4 bg-slate-950/70 backdrop-blur-sm">
            <div className="bg-white dark:bg-slate-900 rounded-3xl p-6 sm:p-8 max-w-md w-full border border-slate-200 dark:border-slate-800 shadow-2xl space-y-4">
              <h3 className="text-lg font-bold text-slate-900 dark:text-white">
                Yangi doimiy qahramon qo'shish
              </h3>

              <form onSubmit={handleAddCharacter} className="space-y-4 text-xs">
                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    Qahramon ismi *
                  </label>
                  <input
                    type="text"
                    required
                    value={newName}
                    onChange={(e) => setNewName(e.target.value)}
                    placeholder="Masalan: Mittivoy Bot"
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    Seriya yoki multfilm to'plami nomi
                  </label>
                  <input
                    type="text"
                    value={newSeries}
                    onChange={(e) => setNewSeries(e.target.value)}
                    placeholder="Masalan: Robotlar Sarguzashti"
                    className="w-full px-3 py-2 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div>
                  <label className="block font-bold text-slate-700 dark:text-slate-300 mb-1">
                    Vizual tavsif (Prompt) *
                  </label>
                  <textarea
                    rows={3}
                    required
                    value={newPrompt}
                    onChange={(e) => setNewPrompt(e.target.value)}
                    placeholder="Qahramonning tashqi ko'rinishi, kiyimlari, ranglari..."
                    className="w-full p-3 rounded-xl bg-slate-50 dark:bg-slate-800 border border-slate-200 dark:border-slate-700 text-xs focus:ring-2 focus:ring-indigo-500"
                  />
                </div>

                <div className="pt-2 flex items-center justify-end gap-2">
                  <button
                    type="button"
                    onClick={() => setModalOpen(false)}
                    className="px-4 py-2 rounded-xl border border-slate-200 dark:border-slate-700 text-slate-600 dark:text-slate-300 font-bold"
                  >
                    Bekor qilish
                  </button>
                  <button
                    type="submit"
                    className="px-5 py-2 rounded-xl bg-indigo-600 text-white font-bold"
                  >
                    Saqlash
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
