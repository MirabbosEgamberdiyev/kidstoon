package uz.kidstoon.api.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uz.kidstoon.api.dto.NotificationDtos.TelegramPairingResponse;
import uz.kidstoon.common.enums.UserAccountStatus;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.NotificationPreference;
import uz.kidstoon.domain.entity.TelegramLinkToken;
import uz.kidstoon.domain.entity.Tenant;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.NotificationPreferenceRepository;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.TelegramLinkTokenRepository;
import uz.kidstoon.domain.repository.TenantRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationAndTelegramTest {

    @Mock private NotificationRepository notificationRepository;
    @Mock private NotificationPreferenceRepository preferenceRepository;
    @Mock private UserAccountRepository userAccountRepository;
    @Mock private uz.kidstoon.domain.repository.AppUserRepository appUserRepository;
    @Mock private TenantRepository tenantRepository;
    @Mock private EmailService emailService;
    @Mock private EmailTemplateService emailTemplateService;
    @Mock private TelegramNotificationService telegramService;
    @Mock private TelegramLinkTokenRepository tokenRepository;

    private NotificationDispatcher dispatcher;
    private TelegramNotificationService realTelegramService;

    private UUID tenantId;
    private UUID userId;
    private Tenant tenant;
    private UserAccount user;

    @BeforeEach
    void setUp() {
        tenantId = UUID.randomUUID();
        userId = UUID.randomUUID();

        tenant = Tenant.builder().name("Kids Animation Co").build();
        tenant.setId(tenantId);

        user = UserAccount.builder()
                .email("creator@kidstoon.uz")
                .displayName("Creator")
                .locale("uz")
                .status(UserAccountStatus.ACTIVE)
                .telegramChatId(987654321L)
                .build();
        user.setId(userId);

        dispatcher = new NotificationDispatcher(
                notificationRepository,
                preferenceRepository,
                userAccountRepository,
                appUserRepository,
                tenantRepository,
                emailService,
                emailTemplateService,
                telegramService,
                new ObjectMapper()
        );

        realTelegramService = new TelegramNotificationService(tokenRepository, userAccountRepository);
    }

    @Test
    @DisplayName("NotificationDispatcher dispatches in-app, email and telegram when enabled")
    void testDispatchAllChannels() {
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(userAccountRepository.findById(userId)).thenReturn(Optional.of(user));
        when(preferenceRepository.findByUserIdAndChannelAndEventType(any(), any(), any()))
                .thenReturn(Optional.of(NotificationPreference.builder().enabled(true).build()));

        when(emailTemplateService.render(eq("JOB_COMPLETED"), eq("uz"), any()))
                .thenReturn(new EmailTemplateService.RenderedEmail("Multfilmingiz tayyor!", "<b>Tayyor!</b>"));

        NotificationDispatcher.SendNotificationCommand cmd = new NotificationDispatcher.SendNotificationCommand(
                tenantId,
                userId,
                "JOB_COMPLETED",
                "SUCCESS",
                "Multfilm tayyor",
                "Multfilmingiz muvaffaqiyatli renderlandi",
                Map.of("topic", "Quvnoq ayiqcha")
        );

        dispatcher.dispatch(cmd);

        verify(notificationRepository).save(any(Notification.class));
        verify(emailService).sendEmail(eq("creator@kidstoon.uz"), eq("Multfilmingiz tayyor!"), eq("<b>Tayyor!</b>"));
        verify(telegramService).sendTelegramMessage(eq(987654321L), contains("Multfilm tayyor"));
    }

    @Test
    @DisplayName("NotificationDispatcher respects user preference disabling email channel")
    void testDispatchRespectsDisabledChannel() {
        when(tenantRepository.findById(tenantId)).thenReturn(Optional.of(tenant));
        when(userAccountRepository.findById(userId)).thenReturn(Optional.of(user));

        when(preferenceRepository.findByUserIdAndChannelAndEventType(userId, "EMAIL", "JOB_COMPLETED"))
                .thenReturn(Optional.of(NotificationPreference.builder().enabled(false).build()));
        when(preferenceRepository.findByUserIdAndChannelAndEventType(userId, "IN_APP", "JOB_COMPLETED"))
                .thenReturn(Optional.of(NotificationPreference.builder().enabled(true).build()));
        when(preferenceRepository.findByUserIdAndChannelAndEventType(userId, "TELEGRAM", "JOB_COMPLETED"))
                .thenReturn(Optional.of(NotificationPreference.builder().enabled(true).build()));

        NotificationDispatcher.SendNotificationCommand cmd = new NotificationDispatcher.SendNotificationCommand(
                tenantId,
                userId,
                "JOB_COMPLETED",
                "SUCCESS",
                "Multfilm tayyor",
                "Video tayyor",
                Map.of()
        );

        dispatcher.dispatch(cmd);

        verify(notificationRepository).save(any(Notification.class));
        verifyNoInteractions(emailService);
        verify(telegramService).sendTelegramMessage(eq(987654321L), anyString());
    }

    @Test
    @DisplayName("EmailTemplateService formats emails correctly across Uzbek, Russian and English")
    void testEmailTemplateServiceMultiLanguage() {
        EmailTemplateService service = new EmailTemplateService();

        var uz = service.render("JOB_COMPLETED", "uz", Map.of("topic", "Ayiqcha"));
        assertThat(uz.subject()).contains("Multfilmingiz tayyor");

        var ru = service.render("JOB_COMPLETED", "ru", Map.of("topic", "Мишка"));
        assertThat(ru.subject()).contains("Ваш мультфильм готов");

        var en = service.render("JOB_COMPLETED", "en", Map.of("topic", "Little Bear"));
        assertThat(en.subject()).contains("Your cartoon is ready");
    }

    @Test
    @DisplayName("Telegram service generates pairing token and handles deep-link verification")
    void testTelegramPairingFlow() {
        when(userAccountRepository.findById(userId)).thenReturn(Optional.of(user));

        TelegramPairingResponse pairing = realTelegramService.generatePairingToken(userId);
        assertThat(pairing.getToken()).isNotBlank();
        assertThat(pairing.getDeepLinkUrl()).contains("t.me/");
        verify(tokenRepository).save(any(TelegramLinkToken.class));

        // Simulate incoming /start webhook
        TelegramLinkToken linkToken = TelegramLinkToken.builder()
                .token(pairing.getToken())
                .user(user)
                .expiresAt(Instant.now().plusSeconds(600))
                .build();
        when(tokenRepository.findByTokenAndExpiresAtAfter(eq(pairing.getToken()), any()))
                .thenReturn(Optional.of(linkToken));

        boolean paired = realTelegramService.processStartCommand(pairing.getToken(), 123456789L, "kidstoon_animator");
        assertThat(paired).isTrue();
        assertThat(user.getTelegramChatId()).isEqualTo(123456789L);
        assertThat(user.getTelegramUsername()).isEqualTo("kidstoon_animator");
        verify(userAccountRepository).save(user);
    }
}
