import React from 'react';
import { LegalLayout } from '../../components/LegalLayout';

export const TermsPage: React.FC = () => {
  return (
    <LegalLayout
      title="Foydalanish Shartlari (Terms of Service)"
      subtitle="KidsToon Studio platformasidan foydalanish bo'yicha yuridik kelishuv"
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">1. Kirish va Qabul Qilish</h2>
        <p>
          Ushbu Foydalanish Shartlari ("Shartlar") siz ("Foydalanuvchi" yoki "Siz") va "KidsToon Studio LLC" ("Kompaniya", "Biz") o'rtasida tuzilgan yuridik bitim hisoblanadi. KidsToon Studio veb-sayti va platforma xizmatlaridan foydalanish orqali siz ushbu Shartlarni to'liq qabul qilganingizni tasdiqlaysiz.
        </p>
        <p>
          Agar siz ushbu shartlarga rozi bo'lmasangiz, platformadan foydalanishni darhol to'xtatishingiz lozim. Platformadan faqat 18 yoshga to'lgan yoki ota-onasi/qonuniy vasiysining roziligini olgan shaxslar ro'yxatdan o'tishi mumkin.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">2. Xizmatlarning Tavsifi</h2>
        <p>
          KidsToon Studio foydalanuvchilarga sun'iy intellekt texnologiyalari (matn yaratish, rasm generatsiyasi, musiqa sintezi va video yig'ish) yordamida bolalar uchun musiqiy va tarbiyaviy animatsion videolarni loyihalash, tahrirlash va eksport qilish imkonini beradi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">3. Hisob Qaydnoma va Xavfsizlik</h2>
        <p>
          Siz o'z hisob qaydnomangiz ma'lumotlarini (login, parol, 2FA kodlari) maxfiy saqlashga to'liq mas'ulsiz. Hisobingiz orqali amalga oshirilgan har qanday harakatlar uchun siz javobgarsiz. Shubhali harakatlar sezilganda zudlik bilan qo'llab-quvvatlash xizmatiga xabar berishingiz shart.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">4. Intellektual Mulk va Mualliflik Huquqlari</h2>
        <p>
          <strong>4.1. Platforma huquqlari:</strong> KidsToon Studio logotipi, platforma kodi, dizayn tizimlari va AI quvurlari Kompaniyaga tegishli bo'lib, xalqaro mualliflik huquqi qonunlari bilan himoyalanadi.
        </p>
        <p>
          <strong>4.2. Yaratilgan kontent:</strong> Foydalanuvchi tomonidan haq to'langan rejalar (Creator, Studio, Enterprise) doirasida yaratilgan yakuniy animatsion videolarga bo'lgan to'liq tijoriy foydalanish huquqi (Commercial Rights) foydalanuvchiga tegishlidir. Foydalanuvchi ushbu videolarni YouTube va boshqa ommaviy platformalarda monetizatsiya qilish huquqiga ega.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">5. YouTube va Uchinchi Tomon Integratsiyalari</h2>
        <p>
          Platformamiz YouTube API Services orqali avtomatik video yuklash xizmatini taqdim etadi. Ushbu xizmatdan foydalanish orqali foydalanuvchilar YouTube Foydalanish Shartlariga (ToS) rioya qilish majburiyatini oladilar.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">6. Obuna va To‘lovlar</h2>
        <p>
          Pullik tariflar (Creator, Studio) oylik yoki yillik obuna asosida ishlaydi. To'lovlar Payme, Click, Uzum yoki xalqaro bank kartalari orqali xavfsiz qabul qilinadi. Har bir obuna ma'lum miqdordagi kreditlarni taqdim etadi. Foydalanilmagan oylik kreditlar keyingi davrga o'tishi mumkin bo'lgan qoidalarga bo'ysunadi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">7. Javobgarlikni Cheklash</h2>
        <p>
          KidsToon Studio "mavjud holatda" ("AS IS") taqdim etiladi. Sun'iy intellekt tomonidan generatsiya qilingan har qanday kontentni yakuniy e'lon qilishdan oldin tekshirish foydalanuvchining zimmasidadir. Kompaniya uchinchi tomon platformalari (masalan, YouTube qoidalari o'zgarishi natijasida kanalga cheklov qo'yilishi) sababli yuzaga keladigan zararlar uchun javobgar bo'lmaydi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">8. O'zgarishlar va Aloqa</h2>
        <p>
          Biz ushbu Shartlarni vaqti-vaqti bilan yangilash huquqiga egamiz. Muhim o'zgarishlar yuz berganda hisob qaydnomangizdagi email orqali bildirishnoma yuboriladi.
        </p>
        <p className="text-slate-500 text-xs pt-2">
          Savollar bo'yicha: legal@kidstoon.uz yoki Toshkent shahri, Yunusobod tumani, Amir Temur shoh ko'chasi 107-uy.
        </p>
      </section>
    </LegalLayout>
  );
};
