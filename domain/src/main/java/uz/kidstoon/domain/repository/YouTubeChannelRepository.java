package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.YouTubeChannel;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface YouTubeChannelRepository extends JpaRepository<YouTubeChannel, UUID> {
    Optional<YouTubeChannel> findByChannelId(String channelId);
    List<YouTubeChannel> findByActiveTrue();
    List<YouTubeChannel> findByAccountId(UUID accountId);
    List<YouTubeChannel> findByTenantId(UUID tenantId);
    List<YouTubeChannel> findByTenantIdAndActiveTrue(UUID tenantId);
    Optional<YouTubeChannel> findByIdAndTenantId(UUID id, UUID tenantId);
    List<YouTubeChannel> findAllByIdInAndTenantId(List<UUID> ids, UUID tenantId);
}
