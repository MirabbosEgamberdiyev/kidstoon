package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.TokenStatus;
import uz.kidstoon.domain.entity.YouTubeAccount;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface YouTubeAccountRepository extends JpaRepository<YouTubeAccount, UUID> {
    Optional<YouTubeAccount> findByGoogleSubject(String googleSubject);
    Optional<YouTubeAccount> findByTenantIdAndGoogleSubject(UUID tenantId, String googleSubject);
    List<YouTubeAccount> findByTokenStatus(TokenStatus status);
    List<YouTubeAccount> findByTenantId(UUID tenantId);
    Optional<YouTubeAccount> findByIdAndTenantId(UUID id, UUID tenantId);
}
