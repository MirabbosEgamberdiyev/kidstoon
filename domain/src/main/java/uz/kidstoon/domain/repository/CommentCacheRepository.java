package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.common.enums.ModerationStatus;
import uz.kidstoon.domain.entity.CommentCache;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface CommentCacheRepository extends JpaRepository<CommentCache, UUID> {
    Optional<CommentCache> findByIdAndTenantId(UUID id, UUID tenantId);
    Optional<CommentCache> findByYoutubeCommentId(String youtubeCommentId);
    Page<CommentCache> findByChannelIdAndModerationStatus(UUID channelId, ModerationStatus status, Pageable pageable);
    Page<CommentCache> findByChannelIdAndTenantIdAndModerationStatus(UUID channelId, UUID tenantId, ModerationStatus status, Pageable pageable);
    Page<CommentCache> findByModerationStatus(ModerationStatus status, Pageable pageable);
    Page<CommentCache> findByTenantIdAndModerationStatus(UUID tenantId, ModerationStatus status, Pageable pageable);
}
