package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.Playlist;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface PlaylistRepository extends JpaRepository<Playlist, UUID> {
    List<Playlist> findByChannelId(UUID channelId);
    Optional<Playlist> findByChannelIdAndSeriesId(UUID channelId, UUID seriesId);
    Optional<Playlist> findByChannelIdAndYoutubePlaylistId(UUID channelId, String youtubePlaylistId);
}
