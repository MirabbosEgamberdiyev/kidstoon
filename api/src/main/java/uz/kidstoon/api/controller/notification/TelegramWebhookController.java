package uz.kidstoon.api.controller.notification;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.notification.TelegramNotificationService;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

@Slf4j
@RestController
@RequestMapping("/api/v1/public/telegram")
@RequiredArgsConstructor
public class TelegramWebhookController {

    private final TelegramNotificationService telegramService;

    @Value("${kidstoon.telegram.webhook-secret:}")
    private String webhookSecret;

    @PostMapping("/webhook")
    public ResponseEntity<String> handleTelegramUpdate(
            @RequestHeader(value = "X-Telegram-Bot-Api-Secret-Token", required = false) String incomingSecret,
            @RequestBody JsonNode update
    ) {
        if (!isValidSecret(incomingSecret)) {
            log.warn("Rejected Telegram webhook request with missing or invalid secret token");
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("Invalid webhook secret");
        }
        try {
            JsonNode message = update.path("message");
            if (message.isMissingNode()) {
                return ResponseEntity.ok("OK");
            }

            Long chatId = message.path("chat").path("id").asLong();
            String username = message.path("from").path("username").asText(null);
            String text = message.path("text").asText("");

            if (text.startsWith("/start ")) {
                String token = text.substring(7).trim();
                log.info("Received Telegram /start token: {} from chatId: {}", token, chatId);
                telegramService.processStartCommand(token, chatId, username);
            }

            return ResponseEntity.ok("OK");
        } catch (Exception e) {
            log.error("Error processing Telegram webhook", e);
            return ResponseEntity.ok("OK"); // Always return 200 to Telegram
        }
    }

    private boolean isValidSecret(String incomingSecret) {
        if (webhookSecret == null || webhookSecret.isBlank() || incomingSecret == null) {
            return false;
        }
        return MessageDigest.isEqual(
                webhookSecret.getBytes(StandardCharsets.UTF_8),
                incomingSecret.getBytes(StandardCharsets.UTF_8)
        );
    }
}
