# O‘zbekiston Respublikasida Elektron To‘lovlar va SaaS Xizmatlarini Fiskallashtirish Qo‘llanmasi (KidsToon Studio)

## 1. Qonunchilik va Normativ Asoslar

KidsToon Studio platformasi O‘zbekiston Respublikasi hududida yuridik va jismoniy shaxslardan milliy valyuta (UZS) orqali Payme va Click tizimlari yordamida to‘lovlarni qabul qilganda quyidagi normativ-huquqiy hujjatlarga amal qiladi:

1. **Vazirlar Mahkamasining 2019-yil 23-noyabrdagi 943-son qarori:**
   - Onlayn nazorat-kassa mashinalari (Onlayn-NKM) va virtual kassalar qo‘llanilishini ta'minlash tartibi to‘g‘risida.
2. **Vazirlar Mahkamasining 2021-yil 24-avgustdagi 525-son qarori:**
   - Elektron tijorat bitimlarini amalga oshirishda elektron cheklar va fiskal belgilarni shakllantirish tartibi.
3. **Soliq Kodeksi (yangi tahrir):**
   - Naqdsiz shaklda elektron to‘lov tizimlari orqali xarid amalga oshirilganda xaridorga QR-kodli elektron fiskal chek taqdim etilishi shart.

---

## 2. Xizmatlar Klassifikatori (MXIK / IKPU)

Har bir chiqarilgan hisob-faktura va chekda O‘zbekiston Respublikasi Davlat Soliq Qo‘mitasi (DSQ) tasdiqlagan MXIK (Mahsulotlar va xizmatlarning yagona elektron milliy klassifikatori) kodi ko‘rsatilishi shart:

- **MXIK (IKPU) Kodi:** `05809001001000000`  
- **Tavsifi:** Dasturiy ta'minotdan foydalanish huquqi va SaaS (Software-as-a-Service) xizmatlari.
- **QQS stavkasi:** 12% (agar korxona QQS to‘lovchisi bo‘lsa) yoki QQSsiz (aylanmadan olinadigan soliq to‘lovchilari uchun).

---

## 3. Integratsiya Modellari

KidsToon Studio arxitekturasi fiskallashtirish uchun ikki xil yondashuvni qo‘llab-quvvatlaydi:

### Model A: To‘lov Tizimlari (Payme Business & Click E-POS) Orqali Avtomatlashtirilgan Fiskallashtirish (Tavsiya etiladi)
- Payme va Click o‘zlarining serverlarida ro‘yxatdan o‘tgan virtual kassa apparatlari (Virtual KKM) bilan integratsiyalashgan.
- To‘lov muvaffaqiyatli yakunlanganda (`PerformTransaction` yoki `Complete`), to‘lov provayderi Soliq.uz (OFD - Fiskal ma'lumotlar operatori) orqali fiskal chekni avtomatik ro‘yxatdan o‘tkazadi.
- Provayder chek havolasi (`fiscal_receipt_url`), fiskal belgi (`fiscal_sign`) va QR-kod ma'lumotlarini qaytaradi.
- KidsToon platformasi bu ma'lumotlarni `invoice` jadvalida saqlaydi va foydalanuvchiga PDF/HTML ko‘rinishida taqdim etadi.

### Model B: Virtual KKM / E-POS Provayderi Bilan To‘g‘ridan-to‘g‘ri API Integratsiyasi
Agar to‘lovlar to‘g‘ridan-to‘g‘ri bank kartalari yoki bank rekvizitlari orqali qabul qilinsa:
- Sertifikatlangan virtual kassa provayderlari (masalan, **Didox.uz**, **Factura.uz**, **Bilimdon E-POS**, **SmartPOS**) API'si ulanadi.
- So‘rov formati:
  ```json
  {
    "receipt_id": "INV-2026-000001",
    "received_cash": 0,
    "received_card": 15000000,
    "items": [
      {
        "name": "KidsToon Studio Ijodkor rejasi",
        "ikpu": "05809001001000000",
        "price": 15000000,
        "quantity": 1000,
        "vat_percent": 0
      }
    ]
  }
  ```
- OFD javobi:
  ```json
  {
    "fiscal_sign": "981273918237",
    "receipt_url": "https://my.soliq.uz/check?sign=981273918237",
    "qr_code_url": "https://ofd.soliq.uz/qr?..."
  }
  ```

---

## 4. KidsToon Studio Ma'lumotlar Tuzilmasi

Fiskal ma'lumotlar PostgreSQL `invoice` jadvalida quyidagi ustunlarda saqlanadi:
- `invoice_number`: Unikal ketma-ket hisob-faktura raqami (`INV-YYYY-XXXXXX`).
- `recipient_tax_id`: To‘lovchi korxona STIR (INN) yoki jismoniy shaxs JShShIR raqami.
- `items`: MXIK kodi, xizmat nomi va narxlari keltirilgan JSON massiv.
- `fiscal_sign`: OFD tomonidan berilgan unikal fiskal belgi.
- `fiscal_receipt_url`: Soliq.uz tekshiruv havolasi.
- `pdf_s3_key`: MinIO/S3'ga yuklangan elektron kvitansiya fayli.

Platformaning `InvoiceService` xizmati cheklarni avtomatlashtirilgan tarzda shakllantiradi va yuklab olish imkoniyatini taqdim etadi.
