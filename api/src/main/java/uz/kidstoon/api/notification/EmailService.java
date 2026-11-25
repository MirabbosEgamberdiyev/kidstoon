package uz.kidstoon.api.notification;

public interface EmailService {
    void sendEmail(String to, String subject, String bodyHtml);
}
