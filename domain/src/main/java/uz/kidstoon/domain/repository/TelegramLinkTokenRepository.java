package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.TelegramLinkToken;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TelegramLinkTokenRepository extends JpaRepository<TelegramLinkToken, UUID> {

    Optional<TelegramLinkToken> findByTokenAndExpiresAtAfter(String token, Instant now);

    void deleteByUserId(UUID userId);
}
