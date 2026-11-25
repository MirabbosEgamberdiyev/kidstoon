package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.TokenStatus;
import uz.kidstoon.domain.entity.Notification;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.repository.NotificationRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;
import uz.kidstoon.youtube.auth.GoogleOAuthService;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class TokenHealthJob {

    private final YouTubeAccountRepository accountRepository;
    private final GoogleOAuthService oAuthService;
    private final NotificationRepository notificationRepository;

    @Scheduled(cron = "${kidstoon.scheduler.token-health-cron:0 */30 * * * ?}")
    @SchedulerLock(name = "TokenHealthJob", lockAtLeastFor = "PT5M", lockAtMostFor = "PT25M")
    @Transactional
    public void checkTokenHealth() {
        log.info("Starting scheduled TokenHealthJob execution");

        List<YouTubeAccount> accounts = accountRepository.findAll();
        int healthy = 0;
        int failed = 0;

        for (YouTubeAccount account : accounts) {
            if (account.getTokenStatus() == TokenStatus.REVOKED) {
                continue;
            }

            try {
                // Proactively test token refresh
                String accessToken = oAuthService.getFreshAccessToken(account);
                if (accessToken != null && !accessToken.isBlank()) {
                    healthy++;
                }
            } catch (Exception e) {
                failed++;
                log.warn("Token health check failed for account {} ({}): {}",
                        account.getEmail(), account.getId(), e.getMessage());

                account.setTokenStatus(TokenStatus.NEEDS_RECONNECT);
                accountRepository.save(account);

                // Notify admin/owner about revoked or invalid token
                if (account.getConnectedBy() != null) {
                    notificationRepository.save(Notification.builder()
                            .tenant(account.getTenant())
                            .user(account.getConnectedBy())
                            .type("YOUTUBE_TOKEN_EXPIRED")
                            .payloadJson(String.format(
                                    "{\"accountId\":\"%s\",\"email\":\"%s\",\"message\":\"Google authorization expired or revoked. Please reconnect.\"}",
                                    account.getId(), account.getEmail()
                            ))
                            .build());
                }
            }
        }

        log.info("TokenHealthJob completed: {} healthy, {} requiring reconnection", healthy, failed);
    }
}
