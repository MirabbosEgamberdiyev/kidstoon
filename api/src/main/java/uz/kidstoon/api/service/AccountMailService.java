package uz.kidstoon.api.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uz.kidstoon.api.notification.EmailService;
import uz.kidstoon.api.notification.EmailTemplateService;
import uz.kidstoon.domain.entity.UserAccount;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Builds and sends the password-reset / email-verification emails in the recipient's locale.
 * Delivery runs on a separate executor so the response time does not reveal whether an account exists.
 * Raw tokens (and therefore links) are never logged here.
 */
@Slf4j
@Service
public class AccountMailService {

    private final EmailService emailService;
    private final EmailTemplateService templates;
    private final String baseUrl;
    private final Executor executor;

    @Autowired
    public AccountMailService(EmailService emailService,
                              EmailTemplateService templates,
                              @Value("${kidstoon.app.public-base-url:http://localhost:3000}") String baseUrl) {
        this(emailService, templates, baseUrl, Executors.newVirtualThreadPerTaskExecutor());
    }

    public AccountMailService(EmailService emailService, EmailTemplateService templates, String baseUrl, Executor executor) {
        this.emailService = emailService;
        this.templates = templates;
        this.baseUrl = baseUrl == null ? "" : baseUrl.trim().replaceAll("/+$", "");
        this.executor = executor;
    }

    public void sendPasswordReset(UserAccount user, String rawToken) {
        send(user, "PASSWORD_RESET", "/reset-password?token=" + rawToken);
    }

    public void sendEmailVerification(UserAccount user, String rawToken) {
        send(user, "EMAIL_VERIFICATION", "/verify-email?token=" + rawToken);
    }

    private void send(UserAccount user, String eventType, String path) {
        String to = user.getEmail();
        String locale = user.getLocale();
        String link = baseUrl + path;
        java.util.UUID userId = user.getId();
        executor.execute(() -> {
            try {
                var rendered = templates.renderLinkEmail(eventType, locale, link);
                emailService.sendEmail(to, rendered.subject(), rendered.bodyHtml());
            } catch (Exception e) {
                log.error("Failed to send {} email to user {}", eventType, userId);
            }
        });
    }
}
