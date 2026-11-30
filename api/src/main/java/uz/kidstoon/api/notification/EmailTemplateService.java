package uz.kidstoon.api.notification;

import org.springframework.stereotype.Service;
import org.springframework.web.util.HtmlUtils;
import uz.kidstoon.common.i18n.AppLocale;
import uz.kidstoon.common.i18n.Messages;

import java.util.Map;
import java.util.Set;

/**
 * Renders notification emails (subject and HTML body) from the i18n bundles in the recipient's stored
 * locale (uz, ru or en; anything else, including "ru-RU" style tags, is normalized and defaults to uz).
 * All template parameters are HTML-escaped.
 */
@Service
public class EmailTemplateService {

    private static final String BASE_URL = "https://app.kidstoon.uz";
    private static final String BUTTON_STYLE =
            "background:#4F46E5;color:#fff;padding:10px 20px;text-decoration:none;border-radius:6px;";
    private static final Set<String> KNOWN_EVENTS = Set.of(
            "JOB_COMPLETED", "JOB_FAILED", "APPROVAL_NEEDED", "LOW_CREDITS", "CHANNEL_RECONNECT", "SECURITY_ALERT");

    public record RenderedEmail(String subject, String bodyHtml) {}

    public RenderedEmail render(String eventType, String locale, Map<String, String> params) {
        String lang = AppLocale.resolve(locale);
        Map<String, String> p = params != null ? params : Map.of();

        if (eventType == null || !KNOWN_EVENTS.contains(eventType)) {
            return new RenderedEmail(
                    p.getOrDefault("title", Messages.get(lang, "email.default.title")),
                    "<p>" + esc(p.getOrDefault("message", "")) + "</p>"
            );
        }

        String prefix = "email." + eventType + ".";
        String subject = Messages.get(lang, prefix + "subject") + " — " + Messages.get(lang, "email.subjectSuffix");
        String heading = Messages.get(lang, prefix + "heading");

        String body = switch (eventType) {
            case "JOB_COMPLETED", "APPROVAL_NEEDED" -> Messages.get(lang, prefix + "body", topic(lang, p));
            case "JOB_FAILED" -> Messages.get(lang, prefix + "body", topic(lang, p),
                    esc(p.getOrDefault("reason", Messages.get(lang, "email.default.reason"))));
            case "LOW_CREDITS" -> Messages.get(lang, prefix + "body", esc(p.getOrDefault("balance", "0")));
            case "CHANNEL_RECONNECT" -> Messages.get(lang, prefix + "body",
                    esc(p.getOrDefault("channelName", Messages.get(lang, "email.default.channel"))));
            default -> Messages.get(lang, prefix + "body",
                    esc(p.getOrDefault("details", Messages.get(lang, "email.default.securityDetails"))));
        };

        StringBuilder html = new StringBuilder("<div style='font-family:sans-serif;'><h2>")
                .append(heading).append("</h2><p>").append(body).append("</p>");
        if (Messages.has(lang, prefix + "cta")) {
            html.append("<p><a href='").append(BASE_URL).append("/jobs/")
                    .append(esc(p.getOrDefault("jobId", ""))).append("' style='").append(BUTTON_STYLE).append("'>")
                    .append(Messages.get(lang, prefix + "cta")).append("</a></p>");
        }
        if (Messages.has(lang, prefix + "footer")) {
            html.append("<p>").append(Messages.get(lang, prefix + "footer")).append("</p>");
        }
        html.append("</div>");
        return new RenderedEmail(subject, html.toString());
    }

    /** Renders a single-call-to-action account email (PASSWORD_RESET / EMAIL_VERIFICATION) around the given link. */
    public RenderedEmail renderLinkEmail(String eventType, String locale, String link) {
        String lang = AppLocale.resolve(locale);
        String prefix = "email." + eventType + ".";
        String subject = Messages.get(lang, prefix + "subject") + " — " + Messages.get(lang, "email.subjectSuffix");
        String safeLink = esc(link);
        String html = "<div style='font-family:sans-serif;'><h2>" + Messages.get(lang, prefix + "heading") + "</h2><p>"
                + Messages.get(lang, prefix + "body") + "</p><p><a href='" + safeLink + "' style='" + BUTTON_STYLE + "'>"
                + Messages.get(lang, prefix + "cta") + "</a></p><p style='word-break:break-all;font-size:12px;'>"
                + safeLink + "</p><p>" + Messages.get(lang, prefix + "footer") + "</p></div>";
        return new RenderedEmail(subject, html);
    }

    private static String topic(String lang, Map<String, String> p) {
        return esc(p.getOrDefault("topic", Messages.get(lang, "email.default.topic")));
    }

    private static String esc(String value) {
        return HtmlUtils.htmlEscape(value == null ? "" : value);
    }
}
