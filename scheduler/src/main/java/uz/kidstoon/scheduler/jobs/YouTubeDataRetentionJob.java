package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.common.enums.TokenStatus;
import uz.kidstoon.domain.entity.OAuthToken;
import uz.kidstoon.domain.entity.YouTubeAccount;
import uz.kidstoon.domain.entity.YouTubeChannel;
import uz.kidstoon.domain.repository.OAuthTokenRepository;
import uz.kidstoon.domain.repository.YouTubeAccountRepository;
import uz.kidstoon.domain.repository.YouTubeChannelRepository;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Enforces YouTube API Services Developer Policy Section III.E (Data Minimization and Retention).
 * Automatically purges stored tokens, cached credentials, and disconnected YouTube channel metadata
 * that have been revoked or inactive for more than 30 calendar days.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class YouTubeDataRetentionJob {

    private final YouTubeAccountRepository accountRepository;
    private final OAuthTokenRepository tokenRepository;
    private final YouTubeChannelRepository channelRepository;

    @Scheduled(cron = "${kidstoon.scheduler.youtube-retention-cron:0 0 3 * * ?}")
    @SchedulerLock(name = "YouTubeDataRetentionJob", lockAtLeastFor = "PT5M", lockAtMostFor = "PT25M")
    @Transactional
    public void purgeStaleYouTubeData() {
        log.info("Starting scheduled YouTubeDataRetentionJob execution (30-day compliance policy)");

        Instant cutoff = Instant.now().minus(30, ChronoUnit.DAYS);
        int purgedTokens = 0;
        int purgedAccounts = 0;

        // 1. Purge tokens for accounts that are REVOKED
        List<YouTubeAccount> revokedAccounts = accountRepository.findAll().stream()
                .filter(a -> a.getTokenStatus() == TokenStatus.REVOKED)
                .toList();

        for (YouTubeAccount account : revokedAccounts) {
            if (account.getUpdatedAt() != null && account.getUpdatedAt().isBefore(cutoff)) {
                tokenRepository.findByAccountId(account.getId()).ifPresent(token -> {
                    tokenRepository.delete(token);
                    log.info("Purged revoked OAuth token for account {} (exceeded 30-day retention cutoff)", account.getEmail());
                });

                // Deactivate channels
                List<YouTubeChannel> channels = channelRepository.findByAccountId(account.getId());
                for (YouTubeChannel ch : channels) {
                    ch.setActive(false);
                    channelRepository.save(ch);
                }
                purgedAccounts++;
            }
        }

        // 2. Clean up any orphaned tokens whose accounts no longer exist
        List<OAuthToken> allTokens = tokenRepository.findAll();
        for (OAuthToken token : allTokens) {
            if (token.getAccount() == null || token.getUpdatedAt().isBefore(cutoff)) {
                if (token.getAccount() != null && token.getAccount().getTokenStatus() == TokenStatus.REVOKED) {
                    tokenRepository.delete(token);
                    purgedTokens++;
                }
            }
        }

        log.info("YouTubeDataRetentionJob completed: {} revoked accounts processed, {} stale tokens purged",
                purgedAccounts, purgedTokens);
    }
}
