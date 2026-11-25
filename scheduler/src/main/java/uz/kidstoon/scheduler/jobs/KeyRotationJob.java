package uz.kidstoon.scheduler.jobs;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import uz.kidstoon.domain.entity.OAuthToken;
import uz.kidstoon.domain.repository.OAuthTokenRepository;
import uz.kidstoon.youtube.vault.TokenVaultService;

import java.util.List;

/**
 * Clustered ShedLock background job that scans for OAuth tokens encrypted with
 * legacy/historical key IDs and seamlessly rotates them to the active primary key.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class KeyRotationJob {

    private final OAuthTokenRepository tokenRepository;
    private final TokenVaultService tokenVaultService;

    @Scheduled(cron = "${kidstoon.scheduler.key-rotation.cron:0 30 2 * * ?}") // 02:30 AM daily
    @SchedulerLock(name = "KeyRotationJob", lockAtMostFor = "PT15M", lockAtLeastFor = "PT1M")
    @Transactional
    public void executeKeyRotation() {
        String activeKeyId = tokenVaultService.getPrimaryKeyId();
        List<OAuthToken> tokens = tokenRepository.findAll();

        int rotatedCount = 0;
        for (OAuthToken token : tokens) {
            if (token.getKeyId() != null && !token.getKeyId().equals(activeKeyId)) {
                String oldKeyId = token.getKeyId();
                log.info("Rotating encryption keys for OAuthToken {} (old key: {}, new key: {})",
                        token.getId(), oldKeyId, activeKeyId);

                try {
                    TokenVaultService.EncryptedToken rotated = tokenVaultService.reEncrypt(
                            token.getEncryptedRefreshToken(),
                            token.getIv(),
                            oldKeyId
                    );

                    token.setEncryptedRefreshToken(rotated.getCipherTextBase64());
                    token.setIv(rotated.getIvHex());
                    token.setKeyId(activeKeyId);
                    tokenRepository.save(token);
                    rotatedCount++;
                    log.info("Successfully rotated encryption key for OAuthToken {}", token.getId());

                } catch (Exception e) {
                    log.error("Failed to rotate key for OAuthToken {}: {}", token.getId(), e.getMessage(), e);
                }
            }
        }

        if (rotatedCount > 0) {
            log.info("Key rotation job completed: rotated {} tokens to active keyId '{}'", rotatedCount, activeKeyId);
        } else {
            log.debug("Key rotation job: all tokens are up to date with active keyId '{}'", activeKeyId);
        }
    }
}
