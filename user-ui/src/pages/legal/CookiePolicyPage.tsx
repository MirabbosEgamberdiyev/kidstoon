import React from 'react';
import { LegalLayout } from '../../components/LegalLayout';

export const CookiePolicyPage: React.FC = () => {
  return (
    <LegalLayout
      title="Cookie Siyosati (Cookie Policy)"
      subtitle="Saytimizda ma'lumotlar saqlash va kukilardan foydalanish tartibi"
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">1. Cookie fayllari nima?</h2>
        <p>
          Cookie (kuki) — bu siz veb-saytga tashrif buyurganingizda qurilmangizga (kompyuter, telefon, planshet) saqlanadigan kichik matnli fayllar. Ular veb-saytning to'g'ri ishlashi, foydalanuvchi sozlamalarini eslab qolish va xavfsiz autentifikatsiyani ta'minlash uchun xizmat qiladi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">2. Biz foydalanadigan cookie turlari</h2>
        <div className="space-y-4">
          <div className="p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/40">
            <h3 className="font-bold text-slate-900 dark:text-white">A. Majburiy (Zaruriy) Cookielar</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              Foydalanuvchi sessiyasini boshqarish, xavfsiz kirish (JWT / Refresh tokens), CSRF himoyasi va 2FA jarayonlarini amalga oshirish uchun shart. Bularsiz tizimga kirish imkonsiz.
            </p>
          </div>

          <div className="p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/40">
            <h3 className="font-bold text-slate-900 dark:text-white">B. Funksional Cookielar</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              Siz tanlagan til (o'zbekcha, ruscha, inglizcha) va rang mavzusini (tungi/kunduzgi rejim) saqlab qoladi.
            </p>
          </div>

          <div className="p-4 rounded-xl border border-slate-200 dark:border-slate-800 bg-slate-50 dark:bg-slate-800/40">
            <h3 className="font-bold text-slate-900 dark:text-white">C. Xavfsizlik Cookielari</h3>
            <p className="text-xs text-slate-600 dark:text-slate-400 mt-1">
              Ruxsatsiz urinishlarni, hisobni o'g'irlash harakatlarini va bot hujumlarini aniqlashda yordam beradi.
            </p>
          </div>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">3. Cookielarni qanday boshqarish mumkin?</h2>
        <p>
          Siz o'z brauzeringiz sozlamalari orqali cookielarni o'chirib tashlashingiz yoki ularni saqlashni bloklashingiz mumkin. Ammo esda tutingki, majburiy cookielar o'chirilsa, KidsToon Studio platformasiga kirish va multfilm yaratish imkoni bo'lmaydi.
        </p>
      </section>
    </LegalLayout>
  );
};
