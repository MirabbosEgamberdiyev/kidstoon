package uz.kidstoon.api.notification;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class DefaultEmailService implements EmailService {

    @Value("${kidstoon.mail.enabled:false}")
    private boolean mailEnabled;

    @Value("${kidstoon.mail.from:noreply@kidstoon.uz}")
    private String fromAddress;

    @Override
    public void sendEmail(String to, String subject, String bodyHtml) {
        if (!mailEnabled) {
            log.info("[MOCK EMAIL] To: {} | From: {} | Subject: {}\nBody:\n{}", to, fromAddress, subject, bodyHtml);
            return;
        }

        log.info("Sending transactional email to {} with subject '{}'", to, subject);
        // Production SMTP / SES integration point
    }
}
