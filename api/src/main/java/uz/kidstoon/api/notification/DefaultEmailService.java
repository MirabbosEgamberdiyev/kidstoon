package uz.kidstoon.api.notification;

import jakarta.mail.internet.MimeMessage;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;

/**
 * Sends transactional email over SMTP (spring.mail.*) when {@code kidstoon.mail.enabled=true};
 * otherwise logs metadata only (never the body: it may carry one-time links).
 */
@Slf4j
@Service
public class DefaultEmailService implements EmailService {

    private final ObjectProvider<JavaMailSender> mailSender;

    @Value("${kidstoon.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${kidstoon.mail.from:noreply@kidstoon.uz}")
    private String fromAddress;

    public DefaultEmailService(ObjectProvider<JavaMailSender> mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public void sendEmail(String to, String subject, String bodyHtml) {
        if (!mailEnabled) {
            log.info("[MOCK EMAIL] To: {} | From: {} | Subject: {}", to, fromAddress, subject);
            // Body may carry one-time links (password reset / verification): never emit it above DEBUG.
            log.debug("[MOCK EMAIL] Body:\n{}", bodyHtml);
            return;
        }

        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            // Fail loudly: mail is enabled but no SMTP host is configured (spring.mail.host).
            throw new IllegalStateException("kidstoon.mail.enabled=true but no JavaMailSender is configured (spring.mail.host)");
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, StandardCharsets.UTF_8.name());
            helper.setFrom(fromAddress);
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(bodyHtml, true);
            sender.send(message);
            log.info("Sent transactional email to {} with subject '{}'", to, subject);
        } catch (Exception e) {
            log.error("Failed to send email to {}: {}", to, e.getMessage());
            throw new IllegalStateException("Email delivery failed", e);
        }
    }
}
