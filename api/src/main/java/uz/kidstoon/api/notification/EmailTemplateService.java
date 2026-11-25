package uz.kidstoon.api.notification;

import org.springframework.stereotype.Service;

import java.util.Map;

@Service
public class EmailTemplateService {

    public record RenderedEmail(String subject, String bodyHtml) {}

    public RenderedEmail render(String eventType, String locale, Map<String, String> params) {
        String lang = (locale != null && (locale.equalsIgnoreCase("ru") || locale.equalsIgnoreCase("en")))
                ? locale.toLowerCase()
                : "uz";

        return switch (eventType) {
            case "JOB_COMPLETED" -> renderJobCompleted(lang, params);
            case "JOB_FAILED" -> renderJobFailed(lang, params);
            case "APPROVAL_NEEDED" -> renderApprovalNeeded(lang, params);
            case "LOW_CREDITS" -> renderLowCredits(lang, params);
            case "CHANNEL_RECONNECT" -> renderChannelReconnect(lang, params);
            case "SECURITY_ALERT" -> renderSecurityAlert(lang, params);
            default -> new RenderedEmail(
                    params.getOrDefault("title", "KidsToon Bildirishnoma"),
                    "<p>" + params.getOrDefault("message", "") + "</p>"
            );
        };
    }

    private RenderedEmail renderJobCompleted(String lang, Map<String, String> p) {
        String topic = p.getOrDefault("topic", "Multfilm");
        String jobId = p.getOrDefault("jobId", "");
        return switch (lang) {
            case "ru" -> new RenderedEmail(
                    "Ваш мультфильм готов! — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Мультфильм готов!</h2><p>Генерация мультфильма <strong>%s</strong> успешно завершена.</p><p><a href='https://app.kidstoon.uz/jobs/%s' style='background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;'>Посмотреть видео</a></p></div>", topic, jobId)
            );
            case "en" -> new RenderedEmail(
                    "Your cartoon is ready! — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Cartoon is Ready!</h2><p>Generation of <strong>%s</strong> has completed successfully.</p><p><a href='https://app.kidstoon.uz/jobs/%s' style='background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;'>Watch Video</a></p></div>", topic, jobId)
            );
            default -> new RenderedEmail(
                    "Multfilmingiz tayyor! — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Multfilmingiz tayyor!</h2><p><strong>%s</strong> mavzusidagi multfilm yaratish muvaffaqiyatli yakunlandi.</p><p><a href='https://app.kidstoon.uz/jobs/%s' style='background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;'>Videoni ko'rish</a></p></div>", topic, jobId)
            );
        };
    }

    private RenderedEmail renderJobFailed(String lang, Map<String, String> p) {
        String topic = p.getOrDefault("topic", "Multfilm");
        String reason = p.getOrDefault("reason", "Noma'lum xatolik");
        return switch (lang) {
            case "ru" -> new RenderedEmail(
                    "Ошибка генерации мультфильма — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Генерация не удалась</h2><p>К сожалению, мультфильм <strong>%s</strong> не удалось сгенерировать.<br>Причина: %s</p><p>Потраченные кредиты возвращены на ваш баланс.</p></div>", topic, reason)
            );
            case "en" -> new RenderedEmail(
                    "Cartoon generation failed — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Generation Failed</h2><p>Unfortunately, generation of <strong>%s</strong> failed.<br>Reason: %s</p><p>Spent credits have been refunded to your balance.</p></div>", topic, reason)
            );
            default -> new RenderedEmail(
                    "Multfilm yaratishda xatolik — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Yaratishda xatolik yuz berdi</h2><p>Afsuski, <strong>%s</strong> multfilmini yaratib bo'lmadi.<br>Sabab: %s</p><p>Sarflangan kreditlar hisobingizga to'liq qaytarildi.</p></div>", topic, reason)
            );
        };
    }

    private RenderedEmail renderApprovalNeeded(String lang, Map<String, String> p) {
        String topic = p.getOrDefault("topic", "Multfilm");
        String jobId = p.getOrDefault("jobId", "");
        return switch (lang) {
            case "ru" -> new RenderedEmail(
                    "Требуется подтверждение сценария — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Проверьте сценарий</h2><p>Сценарий для <strong>%s</strong> готов. Подтвердите или отредактируйте его перед рендерингом.</p><p><a href='https://app.kidstoon.uz/jobs/%s' style='background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;'>Проверить сценарий</a></p></div>", topic, jobId)
            );
            case "en" -> new RenderedEmail(
                    "Script approval required — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Review Your Script</h2><p>The script for <strong>%s</strong> is ready. Please review or edit it before video rendering.</p><p><a href='https://app.kidstoon.uz/jobs/%s' style='background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;'>Review Script</a></p></div>", topic, jobId)
            );
            default -> new RenderedEmail(
                    "Ssenariyni tasdiqlash talab qilinadi — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Ssenariyni ko'rib chiqing</h2><p><strong>%s</strong> multfilmining ssenariysi tayyor. Renderlashdan oldin uni ko'rib chiqing yoki tahrirlang.</p><p><a href='https://app.kidstoon.uz/jobs/%s' style='background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;'>Ssenariyni ko'rish</a></p></div>", topic, jobId)
            );
        };
    }

    private RenderedEmail renderLowCredits(String lang, Map<String, String> p) {
        String balance = p.getOrDefault("balance", "0");
        return switch (lang) {
            case "ru" -> new RenderedEmail(
                    "Заканчиваются кредиты — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Низкий баланс кредитов</h2><p>На вашем балансе осталось <strong>%s</strong> кредитов. Пополните баланс для продолжения создания мультфильмов.</p></div>", balance)
            );
            case "en" -> new RenderedEmail(
                    "Low credit balance — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Low Credit Balance</h2><p>You have <strong>%s</strong> credits remaining. Top up to keep creating cartoons.</p></div>", balance)
            );
            default -> new RenderedEmail(
                    "Kreditlar kam qoldi — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Kredit balansingiz kamaydi</h2><p>Hisobingizda faqat <strong>%s</strong> kredit qoldi. Multfilm yaratishni davom ettirish uchun balansingizni to'ldiring.</p></div>", balance)
            );
        };
    }

    private RenderedEmail renderChannelReconnect(String lang, Map<String, String> p) {
        String channelName = p.getOrDefault("channelName", "YouTube Channel");
        return switch (lang) {
            case "ru" -> new RenderedEmail(
                    "Необходимо переподключить YouTube канал — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Требуется переподключение</h2><p>Токен доступа для канала <strong>%s</strong> истек или отозван. Переподключите канал в настройках.</p></div>", channelName)
            );
            case "en" -> new RenderedEmail(
                    "YouTube channel needs reconnection — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Channel Reconnection Needed</h2><p>Access token for <strong>%s</strong> expired or was revoked. Please reconnect the channel.</p></div>", channelName)
            );
            default -> new RenderedEmail(
                    "YouTube kanalini qayta ulash kerak — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Kanalni qayta ulash talab qilinadi</h2><p><strong>%s</strong> kanali uchun ruxsat muddati tugadi. Sozlamalardan kanalni qayta ulang.</p></div>", channelName)
            );
        };
    }

    private RenderedEmail renderSecurityAlert(String lang, Map<String, String> p) {
        String details = p.getOrDefault("details", "Hisobingizga yangi kirish amalga oshirildi");
        return switch (lang) {
            case "ru" -> new RenderedEmail(
                    "Оповещение безопасности — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Безопасность аккаунта</h2><p>%s</p><p>Если это были не вы, немедленно смените пароль.</p></div>", details)
            );
            case "en" -> new RenderedEmail(
                    "Security Alert — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Account Security</h2><p>%s</p><p>If this wasn't you, change your password immediately.</p></div>", details)
            );
            default -> new RenderedEmail(
                    "Xavfsizlik ogohlantirishi — KidsToon Studio",
                    String.format("<div style='font-family:sans-serif;'><h2>Hisob xavfsizligi</h2><p>%s</p><p>Agar bu siz bo'lmasangiz, darhol parolingizni o'zgartiring.</p></div>", details)
            );
        };
    }
}
