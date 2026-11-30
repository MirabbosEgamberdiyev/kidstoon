package uz.kidstoon.api.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.i18n.AppLocale;
import uz.kidstoon.common.i18n.Messages;
import uz.kidstoon.domain.entity.AppUser;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.AppUserRepository;
import uz.kidstoon.domain.repository.NotificationPreferenceRepository;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationDispatcher {

    private final NotificationRepository notificationRepository;
    private final NotificationPreferenceRepository preferenceRepository;
    private final UserAccountRepository userAccountRepository;
    private final AppUserRepository appUserRepository;
    private final TenantRepository tenantRepository;
    private final EmailService emailService;
    private final EmailTemplateService emailTemplateService;
    private final TelegramNotificationService telegramService;
    private final ObjectMapper objectMapper;

    public record SendNotificationCommand(
            UUID tenantId,
            UUID userId,
            String eventType,
            String type, // INFO, WARNING, SUCCESS, ERROR
            String title,
            String message,
            Map<String, String> params
    ) {}

    @Transactional
    public void dispatch(SendNotificationCommand cmd) {
        log.info("Dispatching notification: tenant={}, user={}, eventType={}, title='{}'",
                cmd.tenantId(), cmd.userId(), cmd.eventType(), cmd.title());

        Tenant tenant = tenantRepository.findById(cmd.tenantId()).orElse(null);
        if (tenant == null) {
            log.warn("Cannot dispatch notification: tenant {} not found", cmd.tenantId());
            return;
        }

        UserAccount user = cmd.userId() != null
                ? userAccountRepository.findById(cmd.userId()).orElse(null)
                : null;

        String locale = AppLocale.resolve(user != null ? user.getLocale() : null);
        String title = resolveTitle(cmd, locale);
        String message = resolveMessage(cmd, locale);

        AppUser appUser = cmd.userId() != null
                ? appUserRepository.findById(cmd.userId()).orElse(null)
                : null;

        // 1. In-App Notification (always created unless explicitly disabled)
        if (isChannelEnabled(cmd.userId(), "IN_APP", cmd.eventType())) {
            String metadataJson = "{}";
            try {
                if (cmd.params() != null) {
                    metadataJson = objectMapper.writeValueAsString(cmd.params());
                }
            } catch (Exception e) {
                log.warn("Failed to serialize notification params to JSON", e);
            }

            Notification inApp = Notification.builder()
                    .tenant(tenant)
                    .user(appUser)
                    .title(title)
                    .message(message)
                    .type(cmd.type() != null ? cmd.type() : "INFO")
                    .read(false)
                    .metadataJson(metadataJson)
                    .build();
            notificationRepository.save(inApp);
        }

        // 2. Email Channel
        if (user != null && user.getEmail() != null && isChannelEnabled(cmd.userId(), "EMAIL", cmd.eventType())) {
            try {
                var rendered = emailTemplateService.render(cmd.eventType(), locale, cmd.params() != null ? cmd.params() : Map.of());
                emailService.sendEmail(user.getEmail(), rendered.subject(), rendered.bodyHtml());
            } catch (Exception e) {
                log.error("Failed to send email notification to {}", user.getEmail(), e);
            }
        }

        // 3. Telegram Channel
        if (user != null && user.getTelegramChatId() != null && isChannelEnabled(cmd.userId(), "TELEGRAM", cmd.eventType())) {
            try {
                String telegramText = String.format("📢 *%s*\n\n%s", title, message);
                telegramService.sendTelegramMessage(user.getTelegramChatId(), telegramText);
            } catch (Exception e) {
                log.error("Failed to send Telegram notification to chatId {}", user.getTelegramChatId(), e);
            }
        }
    }

    private static String resolveTitle(SendNotificationCommand cmd, String locale) {
        if (cmd.title() != null && !cmd.title().isBlank()) {
            return cmd.title();
        }
        String key = "notify." + cmd.eventType() + ".title";
        return Messages.has(locale, key) ? Messages.get(locale, key) : Messages.get(locale, "notify.default.title");
    }

    private static String resolveMessage(SendNotificationCommand cmd, String locale) {
        if (cmd.message() != null && !cmd.message().isBlank()) {
            return cmd.message();
        }
        String key = "notify." + cmd.eventType() + ".message";
        if (!Messages.has(locale, key)) {
            return "";
        }
        Map<String, String> p = cmd.params() != null ? cmd.params() : Map.of();
        return switch (cmd.eventType()) {
            case "JOB_COMPLETED", "APPROVAL_NEEDED" -> Messages.get(locale, key, p.getOrDefault("topic", Messages.get(locale, "email.default.topic")));
            case "JOB_FAILED" -> Messages.get(locale, key, p.getOrDefault("topic", Messages.get(locale, "email.default.topic")),
                    p.getOrDefault("reason", Messages.get(locale, "email.default.reason")));
            case "LOW_CREDITS" -> Messages.get(locale, key, p.getOrDefault("balance", "0"));
            case "CHANNEL_RECONNECT" -> Messages.get(locale, key, p.getOrDefault("channelName", Messages.get(locale, "email.default.channel")));
            default -> Messages.get(locale, key, p.getOrDefault("details", Messages.get(locale, "email.default.securityDetails")));
        };
    }

    private boolean isChannelEnabled(UUID userId, String channel, String eventType) {
        if (userId == null) {
            return true;
        }
        return preferenceRepository.findByUserIdAndChannelAndEventType(userId, channel, eventType)
                .map(p -> p.isEnabled())
                .orElse(true); // Default to enabled
    }
}
