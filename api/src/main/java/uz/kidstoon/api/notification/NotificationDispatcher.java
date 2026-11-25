package uz.kidstoon.api.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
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
                    .title(cmd.title())
                    .message(cmd.message())
                    .type(cmd.type() != null ? cmd.type() : "INFO")
                    .read(false)
                    .metadataJson(metadataJson)
                    .build();
            notificationRepository.save(inApp);
        }

        // 2. Email Channel
        if (user != null && user.getEmail() != null && isChannelEnabled(cmd.userId(), "EMAIL", cmd.eventType())) {
            try {
                String locale = user.getLocale() != null ? user.getLocale() : "uz";
                var rendered = emailTemplateService.render(cmd.eventType(), locale, cmd.params() != null ? cmd.params() : Map.of());
                emailService.sendEmail(user.getEmail(), rendered.subject(), rendered.bodyHtml());
            } catch (Exception e) {
                log.error("Failed to send email notification to {}", user.getEmail(), e);
            }
        }

        // 3. Telegram Channel
        if (user != null && user.getTelegramChatId() != null && isChannelEnabled(cmd.userId(), "TELEGRAM", cmd.eventType())) {
            try {
                String telegramText = String.format("📢 *%s*\n\n%s", cmd.title(), cmd.message());
                telegramService.sendTelegramMessage(user.getTelegramChatId(), telegramText);
            } catch (Exception e) {
                log.error("Failed to send Telegram notification to chatId {}", user.getTelegramChatId(), e);
            }
        }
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
