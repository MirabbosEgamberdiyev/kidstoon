package uz.kidstoon.api.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.reactive.function.client.WebClient;
import uz.kidstoon.api.dto.NotificationDtos.TelegramPairingResponse;
import uz.kidstoon.common.error.ErrorCode;
import uz.kidstoon.common.error.KidsToonException;
import uz.kidstoon.common.i18n.AppLocale;
import uz.kidstoon.common.i18n.Messages;
import uz.kidstoon.domain.entity.TelegramLinkToken;
import uz.kidstoon.domain.entity.UserAccount;
import uz.kidstoon.domain.repository.TelegramLinkTokenRepository;
import uz.kidstoon.domain.repository.UserAccountRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Service
@RequiredArgsConstructor
public class TelegramNotificationService {

    private final TelegramLinkTokenRepository tokenRepository;
    private final UserAccountRepository userAccountRepository;

    @Value("${kidstoon.telegram.bot-username:KidsToonStudioBot}")
    private String botUsername;

    @Value("${kidstoon.telegram.bot-token:}")
    private String botToken;

    @Value("${kidstoon.telegram.enabled:false}")
    private boolean telegramEnabled;

    @Transactional
    public TelegramPairingResponse generatePairingToken(UUID userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));

        tokenRepository.deleteByUserId(userId);

        String rawToken = UUID.randomUUID().toString().replace("-", "");
        Instant expiresAt = Instant.now().plus(15, ChronoUnit.MINUTES);

        TelegramLinkToken linkToken = TelegramLinkToken.builder()
                .user(user)
                .token(rawToken)
                .expiresAt(expiresAt)
                .build();
        tokenRepository.save(linkToken);

        String deepLinkUrl = String.format("https://t.me/%s?start=%s", botUsername, rawToken);

        return TelegramPairingResponse.builder()
                .token(rawToken)
                .deepLinkUrl(deepLinkUrl)
                .expiresAt(expiresAt)
                .build();
    }

    @Transactional
    public boolean processStartCommand(String startToken, Long chatId, String telegramUsername) {
        if (startToken == null || startToken.isBlank()) {
            return false;
        }

        var opt = tokenRepository.findByTokenAndExpiresAtAfter(startToken, Instant.now());
        if (opt.isEmpty()) {
            log.warn("Telegram pairing token expired or invalid: {}", startToken);
            return false;
        }

        TelegramLinkToken linkToken = opt.get();
        UserAccount user = linkToken.getUser();
        user.setTelegramChatId(chatId);
        user.setTelegramUsername(telegramUsername);
        userAccountRepository.save(user);

        tokenRepository.delete(linkToken);

        log.info("Successfully linked user {} to Telegram chat ID: {}", user.getEmail(), chatId);

        sendTelegramMessage(chatId, Messages.get(AppLocale.resolve(user.getLocale()), "telegram.linked"));
        return true;
    }

    @Transactional
    public void unlinkTelegram(UUID userId) {
        UserAccount user = userAccountRepository.findById(userId)
                .orElseThrow(() -> new KidsToonException(ErrorCode.RESOURCE_NOT_FOUND, "User not found"));
        user.setTelegramChatId(null);
        user.setTelegramUsername(null);
        userAccountRepository.save(user);
        tokenRepository.deleteByUserId(userId);
        log.info("Unlinked Telegram for user {}", userId);
    }

    public void sendTelegramMessage(Long chatId, String text) {
        if (chatId == null) {
            return;
        }

        if (!telegramEnabled || botToken == null || botToken.startsWith("mock")) {
            log.info("[MOCK TELEGRAM] ChatId: {} | Text: {}", chatId, text);
            return;
        }

        try {
            String url = String.format("https://api.telegram.org/bot%s/sendMessage", botToken);
            Map<String, Object> body = Map.of(
                    "chat_id", chatId,
                    "text", text,
                    "parse_mode", "Markdown"
            );
            WebClient.create().post()
                    .uri(url)
                    .bodyValue(body)
                    .retrieve()
                    .bodyToMono(String.class)
                    .block();
        } catch (Exception e) {
            log.error("Failed to send Telegram message to chatId: {}", chatId, e);
        }
    }
}
