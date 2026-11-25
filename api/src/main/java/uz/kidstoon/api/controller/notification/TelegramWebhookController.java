package uz.kidstoon.api.controller.notification;

import com.fasterxml.jackson.databind.JsonNode;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import uz.kidstoon.api.notification.TelegramNotificationService;

@Slf4j
@RestController
@RequestMapping("/api/v1/public/telegram")
@RequiredArgsConstructor
public class TelegramWebhookController {

    private final TelegramNotificationService telegramService;

    @PostMapping("/webhook")
    public ResponseEntity<String> handleTelegramUpdate(@RequestBody JsonNode update) {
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
}
