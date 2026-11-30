export const creator_e = {
  uz: {
    footer_coppa: "COPPA va Made For Kids talablariga mos",
    footer_telegram: "Telegram qo'llab-quvvatlash",
    app_studio_creator: "Studio Creator",
    unit_credit_one: "kredit",
    unit_credit_few: "kredit",
    unit_credit_many: "kredit",
  },
  ru: {
    footer_coppa: "Соответствует COPPA и Made For Kids",
    footer_telegram: "Поддержка в Telegram",
    app_studio_creator: "Студия Creator",
    unit_credit_one: "кредит",
    unit_credit_few: "кредита",
    unit_credit_many: "кредитов",
  },
  en: {
    footer_coppa: "COPPA & Made For Kids compliant",
    footer_telegram: "Telegram support",
    app_studio_creator: "Creator Studio",
    unit_credit_one: "credit",
    unit_credit_few: "credits",
    unit_credit_many: "credits",
  },
} as const satisfies Record<'uz' | 'ru' | 'en', Record<string, string>>;
