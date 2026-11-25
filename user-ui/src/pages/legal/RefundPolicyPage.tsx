import React from 'react';
import { LegalLayout } from '../../components/LegalLayout';

export const RefundPolicyPage: React.FC = () => {
  return (
    <LegalLayout
      title="To'lovlarni Qaytarish Siyosati (Refund Policy)"
      subtitle="Obunalar, kreditlar va texnik xatoliklar yuzasidan to'lov qaytarish kafolati"
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">1. 7 Kunlik Kafolat (Money-Back Guarantee)</h2>
        <p>
          KidsToon Studio foydalanuvchilariga xizmat sifatiga to'liq ishonch bildiradi. Agar siz Creator yoki Studio tarifiga birinchi marta obuna bo'lsangiz va xizmat kutganingizdek chiqmasa, to'lov amalga oshirilgan kundan boshlab <strong>7 kalendar kuni</strong> ichida to'lovni 100% qaytarib olishingiz mumkin.
        </p>
        <p className="text-xs text-slate-500">
          Shart: 7 kunlik kafolat hisobingizdagi berilgan kreditlarning 80% dan ko'prog'i saqlanib qolgan taqdirdagina amal qiladi. Agar barcha kreditlar sarflangan bo'lsa, xizmat ko'rsatilgan hisoblanadi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">2. Tizim Xatoliklari va Sarflangan Kreditlar</h2>
        <p>
          Agar video generatsiyasi jarayonida KidsToon Studio serverlaridagi texnik uzilish, AI provayderi xatosi yoki renderlash muammosi tufayli vazifa muvaffaqiyatsiz yakunlansa (Job FAILED), sarflangan kreditlar avtomatik tarzda balansingizga to'liq qaytariladi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">3. Obunani Bekor Qilish</h2>
        <p>
          Siz o'z oylik yoki yillik obunangizni istalgan vaqtda shaxsiy kabinetingizdagi "Billing" bo'limida bekor qilishingiz mumkin. Obuna bekor qilinganda, navbatdagi to'lov yechilmaydi va mavjud kreditlaringiz joriy obuna oyi oxirigacha amal qiladi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">4. Pul Qaytarish Qanday Amalga Oshiriladi?</h2>
        <p>
          To'lovni qaytarish bo'yicha arizangiz ma'qullangach, mablag' siz to'lovni amalga oshirgan usul orqali (Payme, Click, Uzum yoki bank kartangizga) 3 dan 10 bank ish kuni ichida to'liq o'tkazib beriladi.
        </p>
        <p className="text-xs text-slate-500">
          Murojaat uchun: billing@kidstoon.uz yoki rasmiy qo'llab-quvvatlash boti.
        </p>
      </section>
    </LegalLayout>
  );
};
