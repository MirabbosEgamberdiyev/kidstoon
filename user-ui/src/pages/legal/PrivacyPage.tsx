import React from 'react';
import { ExternalLink, ShieldCheck, Lock, Eye, Trash2 } from 'lucide-react';
import { LegalLayout } from '../../components/LegalLayout';

export const PrivacyPage: React.FC = () => {
  return (
    <LegalLayout
      title="Maxfiylik Siyosati (Privacy Policy)"
      subtitle="Foydalanuvchi ma'lumotlarini to'plash, saqlash va YouTube API integratsiyasi shartlari"
      version="1.0"
      lastUpdated="2026-03-01"
    >
      <div className="p-4 rounded-2xl bg-amber-50 dark:bg-amber-950/40 border border-amber-200 dark:border-amber-800 text-amber-900 dark:text-amber-200 text-xs leading-relaxed space-y-1">
        <div className="font-bold flex items-center gap-1.5">
          <ShieldCheck className="w-4 h-4 text-amber-600 dark:text-amber-400" />
          <span>Muhim eslatma: YouTube API va Google Foydalanuvchi Ma'lumotlari</span>
        </div>
        <p>
          Ushbu siyosat KidsToon Studio tomonidan YouTube API Services orqali olinadigan ma'lumotlar bilan qanday muomala qilinishini to'liq yoritadi.
        </p>
      </div>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">1. Qanday ma'lumotlarni to'playmiz?</h2>
        <p>
          KidsToon Studio quyidagi toifadagi ma'lumotlarni to'playdi va qayta ishlaydi:
        </p>
        <ul className="list-disc pl-5 space-y-1.5">
          <li><strong>Hisob qaydnomasi ma'lumotlari:</strong> Ism/taxallus, elektron pochta manzili, shifrlangan parol xeshi (Argon2id), til tanlovi.</li>
          <li><strong>Generatsiya ma'lumotlari:</strong> Foydalanuvchi kiritgan promptlar, ssenariy matnlari, qahramon tavsiflari va yaratilgan media fayllar.</li>
          <li><strong>Texnik va jurnal ma'lumotlari:</strong> IP manzil, brauzer turi, sessiya tokenlari va operatsion tizim tafsilotlari.</li>
          <li><strong>To'lov tranzaksiyalari:</strong> To'lov identifikatorlari va statuslari (Kompaniya hech qachon bank kartasi to'liq raqamini yoki CVV kodini saqlamaydi).</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white flex items-center gap-2">
          <span>2. YouTube API Services va Google Ma'lumotlari</span>
        </h2>
        <p>
          KidsToon Studio foydalanuvchilarga o'zlarining yaratilgan multfilmlarini to'g'ridan-to'g'ri YouTube kanallariga joylash (upload) imkonini berish uchun <strong>YouTube API Services</strong> dan foydalanadi.
        </p>
        <div className="space-y-2 bg-slate-100 dark:bg-slate-800/60 p-4 rounded-xl border border-slate-200 dark:border-slate-700 text-xs">
          <p>
            <strong>2.1. Olinadigan Google ma'lumotlari:</strong> Siz Google hisobingiz orqali YouTube ulanishini tasdiqlaganingizda, biz faqatgina quyidagilarni olamiz:
          </p>
          <ul className="list-disc pl-5 space-y-1">
            <li>YouTube kanal identifikatori (Channel ID) va kanal nomi.</li>
            <li>Video va metadata yuklash uchun OAuth ruxsati (<code>https://www.googleapis.com/auth/youtube.upload</code>).</li>
          </ul>
          <p>
            <strong>2.2. Uchinchi tomon shartlari:</strong> KidsToon Studio orqali YouTube ga ulanish orqali siz quyidagilarga rozi bo'lasiz:
          </p>
          <ul className="list-disc pl-5 space-y-1">
            <li>
              <a
                href="https://www.youtube.com/t/terms"
                target="_blank"
                rel="noopener noreferrer"
                className="text-indigo-600 dark:text-indigo-400 font-semibold hover:underline inline-flex items-center gap-1"
              >
                YouTube Foydalanish Shartlari (Terms of Service) <ExternalLink className="w-3 h-3" />
              </a>
            </li>
            <li>
              <a
                href="https://policies.google.com/privacy"
                target="_blank"
                rel="noopener noreferrer"
                className="text-indigo-600 dark:text-indigo-400 font-semibold hover:underline inline-flex items-center gap-1"
              >
                Google Maxfiylik Siyosati (Google Privacy Policy) <ExternalLink className="w-3 h-3" />
              </a>
            </li>
          </ul>
          <p>
            <strong>2.3. Ruxsatni bekor qilish:</strong> Siz istalgan paytda KidsToon Studio platformasining YouTube kanalingizga bo'lgan ruxsatini quyidagi rasmiy havola orqali bekor qilishingiz mumkin:
          </p>
          <p>
            <a
              href="https://myaccount.google.com/permissions"
              target="_blank"
              rel="noopener noreferrer"
              className="text-indigo-600 dark:text-indigo-400 font-bold hover:underline inline-flex items-center gap-1"
            >
              Google Security: Uchinchi tomon ilovalari ruxsatlari (myaccount.google.com/permissions) <ExternalLink className="w-3 h-3" />
            </a>
          </p>
        </div>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">3. COPPA (Bolalar Maxfiyligini Himoya Qilish) Qoidalari</h2>
        <p>
          KidsToon Studio platformasi bolalar uchun multfilm yaratuvchi ijodkorlar, ota-onalar va studiyalar uchun mo'ljallangan. 
        </p>
        <ul className="list-disc pl-5 space-y-1.5">
          <li>Platformadan mustaqil ro'yxatdan o'tish faqat 18 yoshdan katta shaxslar uchun ruxsat etiladi.</li>
          <li>Biz 13 yoshgacha bo'lgan bolalardan ongli ravishda shaxsiy ma'lumotlarni to'plamaymiz.</li>
          <li>YouTube ga yuklanadigan barcha bolalar videolari uchun <code>selfDeclaredMadeForKids=true</code> parametri avtomatik tarzda o'rnatiladi.</li>
        </ul>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">4. Ma'lumotlarni Saqlash va Shifrlash</h2>
        <p>
          Barcha ma'lumotlar uzatilish paytida TLS 1.3 protokoli orqali shifrlanadi. Barcha maxfiy kalitlar va OAuth tokenlari serverlarimizda AES-256 shifrlash standarti va KMS (Key Management Service) bilan xavfsiz saqlanadi.
        </p>
      </section>

      <section className="space-y-3">
        <h2 className="text-lg font-bold text-slate-900 dark:text-white">5. Ma'lumotlarni O'chirish va Foydalanuvchi Huquqlari</h2>
        <p>
          Foydalanuvchilar o'z hisoblarini, kiritilgan promptlarini va yuklangan fayllarini to'liq o'chirish huquqiga ega. Hisob o'chirilganda, unga tegishli barcha API tokenlari, YouTube ulanish kalitlari va saqlangan ma'lumotlar 72 soat ichida tizimdan to'liq va qaytarib bo'lmaydigan qilib yo'q qilinadi.
        </p>
        <p>
          Ma'lumotlarni o'chirish so'rovi uchun hisobingiz profil sozlamalaridagi "Hisobni o'chirish" tugmasidan foydalaning yoki privacy@kidstoon.uz manziliga murojaat qiling.
        </p>
      </section>
    </LegalLayout>
  );
};
