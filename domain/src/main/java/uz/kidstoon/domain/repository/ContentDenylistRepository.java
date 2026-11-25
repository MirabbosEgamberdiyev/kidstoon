package uz.kidstoon.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.ContentDenylist;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ContentDenylistRepository extends JpaRepository<ContentDenylist, UUID> {

    Optional<ContentDenylist> findByTermIgnoreCase(String term);

    List<ContentDenylist> findBySeverity(String severity);

    List<ContentDenylist> findByCategory(String category);
}
