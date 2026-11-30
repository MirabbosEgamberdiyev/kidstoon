package uz.kidstoon.api.notification;

import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DefaultEmailServiceTest {

    @SuppressWarnings("unchecked")
    private static ObjectProvider<JavaMailSender> provider(JavaMailSender sender) {
        ObjectProvider<JavaMailSender> p = mock(ObjectProvider.class);
        when(p.getIfAvailable()).thenReturn(sender);
        return p;
    }

    private static DefaultEmailService service(JavaMailSender sender, boolean enabled) {
        DefaultEmailService svc = new DefaultEmailService(provider(sender));
        ReflectionTestUtils.setField(svc, "mailEnabled", enabled);
        ReflectionTestUtils.setField(svc, "fromAddress", "noreply@kidstoon.uz");
        return svc;
    }

    @Test
    void disabledModeDoesNotSend() {
        JavaMailSender sender = mock(JavaMailSender.class);
        service(sender, false).sendEmail("a@b.uz", "Hi", "<b>x</b>");
        verify(sender, never()).send(any(MimeMessage.class));
    }

    @Test
    void enabledModeSendsHtmlMessageWithFromAndSubject() throws Exception {
        JavaMailSender sender = mock(JavaMailSender.class);
        MimeMessage msg = new MimeMessage(Session.getInstance(new Properties()));
        when(sender.createMimeMessage()).thenReturn(msg);

        service(sender, true).sendEmail("user@test.local", "Salom", "<p>link</p>");

        verify(sender).send(msg);
        assertThat(msg.getSubject()).isEqualTo("Salom");
        assertThat(msg.getFrom()[0].toString()).isEqualTo("noreply@kidstoon.uz");
        assertThat(msg.getAllRecipients()[0].toString()).isEqualTo("user@test.local");
        msg.saveChanges();
        assertThat(msg.getContentType()).containsIgnoringCase("text/html");
    }

    @Test
    void enabledWithoutSenderFailsLoudly() {
        assertThatThrownBy(() -> service(null, true).sendEmail("a@b.uz", "s", "b"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("spring.mail.host");
    }
}
