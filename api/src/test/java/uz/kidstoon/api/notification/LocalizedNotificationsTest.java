package uz.kidstoon.api.notification;

import org.junit.jupiter.api.Test;
import uz.kidstoon.api.sse.JobProgressSseEmitterRegistry;
import uz.kidstoon.api.sse.SseProgressEvent;

import java.lang.reflect.Method;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class LocalizedNotificationsTest {

    private final EmailTemplateService service = new EmailTemplateService();

    @Test
    void approvalEmailFollowsRecipientLocaleIncludingRegionalTags() {
        Map<String, String> p = Map.of("topic", "Bear", "jobId", "j1");
        assertThat(service.render("APPROVAL_NEEDED", "uz", p).subject()).startsWith("Ssenariyni tasdiqlash talab qilinadi");
        assertThat(service.render("APPROVAL_NEEDED", "ru-RU", p).subject()).startsWith("Требуется подтверждение сценария");
        assertThat(service.render("APPROVAL_NEEDED", "en_US", p).subject()).startsWith("Script approval required");
        assertThat(service.render("APPROVAL_NEEDED", "ru", p).bodyHtml()).contains("Проверить сценарий").contains("/jobs/j1");
        assertThat(service.render("APPROVAL_NEEDED", null, p).subject()).startsWith("Ssenariyni");
    }

    @Test
    void allEventsRenderInAllLanguagesAndEscapeParams() {
        for (String lang : new String[]{"uz", "ru", "en"}) {
            for (String ev : new String[]{"JOB_COMPLETED", "JOB_FAILED", "APPROVAL_NEEDED", "LOW_CREDITS", "CHANNEL_RECONNECT", "SECURITY_ALERT"}) {
                var email = service.render(ev, lang, Map.of("topic", "<b>x</b>"));
                assertThat(email.subject()).as(ev + lang).contains("KidsToon Studio");
                assertThat(email.bodyHtml()).as(ev + lang).doesNotContain("<b>x</b>").doesNotContain("{0}");
            }
        }
        assertThat(service.render("JOB_FAILED", "ru", Map.of()).bodyHtml()).contains("Неизвестная ошибка");
        assertThat(service.render("JOB_FAILED", "en", Map.of()).bodyHtml()).contains("Unknown error");
    }

    @Test
    void sseStatusMessageIsLocalizedFromStableCode() throws Exception {
        UUID id = UUID.randomUUID();
        SseProgressEvent event = SseProgressEvent.builder().eventType("STATUS_CHANGE").jobId(id)
                .code("job.script.planned").message("Stsenariy rejalashtirildi").progressPercentage(15).build();

        Method m = JobProgressSseEmitterRegistry.class.getDeclaredMethod("localized", SseProgressEvent.class, String.class);
        m.setAccessible(true);
        SseProgressEvent ru = (SseProgressEvent) m.invoke(null, event, "ru-RU");
        SseProgressEvent en = (SseProgressEvent) m.invoke(null, event, "en");
        SseProgressEvent uz = (SseProgressEvent) m.invoke(null, event, null);

        assertThat(ru.getCode()).isEqualTo("job.script.planned");
        assertThat(ru.getMessage()).isEqualTo("Сценарий и персонажи спланированы");
        assertThat(en.getMessage()).isEqualTo("Script and characters planned");
        assertThat(uz.getMessage()).isEqualTo("Ssenariy va qahramonlar rejalashtirildi");
        assertThat(ru.getProgressPercentage()).isEqualTo(15);

        SseProgressEvent noCode = SseProgressEvent.builder().eventType("X").message("raw").build();
        assertThat(m.invoke(null, noCode, "ru")).isSameAs(noCode);
    }
}
