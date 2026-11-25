import React from 'react';
import { AlertTriangle, ShieldCheck, XCircle } from 'lucide-react';
import { LegalLayout } from '../../components/LegalLayout';

export const AcceptableUsePage: React.FC = () => {
  return (
    <LegalLayout
      title="Qoidalarga Qat'iy Riyo Qilish (Acceptable Use Policy)"
      subtitle="Bolalar xavfsizligi, taqiqlangan mavzular va axloqiy me'yorlar"
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <div className="p-4 rounded-2xl bg-red-50 dark:bg-red-950/40 border border-red-200 dark:border-red-800 text-red-900 dark:text-red-200 text-xs leading-relaxed space-y-1">
        <div className="font-bold flex items-center gap-1.5">
          <AlertTriangle className="w-4 h-4 text-red-600 dark:text-red-400" />
          <span>Qat'iy nol murosasizlik (Zero Tolerance) siyosati</span>
        </div>
        <p>
          KidsToon Studio bolalar uchun mo'ljallangan platforma bo'lib, har qanday noqonuniy yoki bolalarga zarar yetkazuvchi kontent zudlik bilan bloklanadi va tegishli huquq-tartibot organlariga xabar qilinadi.
        </p>
      </div>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">1. Qat'iyan Taqiqlangan Kontent</h2>
        <p>Platformadan foydalangan holda quyidagilarni yaratish, yuklash yoki ulashish qat'iyan man etiladi:</p>
        <ul className="list-disc pl-5 space-y-1.5">
          <li><strong>Bolalarga nisbatan har qanday ekspluatatsiya (CSAM/CSAE):</strong> Bu borada tizimimizda avtomatik ko'p bosqichli AI filtrlari ishlaydi.</li>
          <li><strong>Zo'ravonlik, tajovuz va qo'rqitish:</strong> Qon, jismoniy jarohatlar, bolalarni qo'rqituvchi dahshatli (horror) personajlar.</li>
          <li><strong>Kattalar uchun kontent (NSFW):</strong> Shahvoniy yoki nomaqbul mavzudagi har qanday sahnalar, kiyimlar yoki so'zlar.</li>
          <li><strong>Haqiqiy shaxslar qiyofasi (Deepfakes):</strong> Bolalarning, taniqli shaxslarning yoki siyosatchilarning haqiqiy yuzlarini ularning roziligisiz animatsiyaga aylantirish.</li>
          <li><strong>Nafrat tili va kamsitish:</strong> Millati, dini, irqi, jinsi yoki ijtimoiy kelib chiqishi bo'yicha kamsituvchi kontent.</li>
          <li><strong>Mualliflik huquqini buzish:</strong> Boshqa kompaniyalarga tegishli ro'yxatdan o'tgan brendlar va belgilar (Disney, Marvel, Nickelodeon qahramonlari)dan noqonuniy foydalanish.</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">2. AI Moderatsiya va Avtomatik Tekshiruv</h2>
        <p>
          Har bir kiritilgan prompt, generatsiya qilingan rasm va audio kadr bir nechta moderatsiya filtrlari (LlamaGuard, Google SafeSearch va maxsus KidsSafety qoidalari) orqali tekshiriladi. Agar qoidabuzarlik aniqlansa:
        </p>
        <ul className="list-disc pl-5 space-y-1">
          <li>Generatsiya jarayoni darhol to'xtatiladi;</li>
          <li>Qoidabuzarlik hisobga olinadi va ogohlantirish beriladi;</li>
          <li>Takroriy buzilishlarda hisob qaydnomasi to'lovlar qaytarilmasdan butunlay bloklanadi.</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">3. Qoidabuzarliklar haqida xabar berish</h2>
        <p>
          Agar platformada nomaqbul yoki shubhali kontentga duch kelsangiz, iltimos darhol <strong>safety@kidstoon.uz</strong> elektron manziliga xabar bering.
        </p>
      </section>
    </LegalLayout>
  );
};
