package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.AnalyticsSnapshot;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AnalyticsSnapshotRepository extends JpaRepository<AnalyticsSnapshot, UUID> {
    List<AnalyticsSnapshot> findByChannelIdAndDateBetweenOrderByDateAsc(UUID channelId, LocalDate start, LocalDate end);
    List<AnalyticsSnapshot> findByYoutubeVideoIdOrderByDateAsc(String youtubeVideoId);
    Optional<AnalyticsSnapshot> findByChannelIdAndYoutubeVideoIdAndDate(UUID channelId, String youtubeVideoId, LocalDate date);
}
