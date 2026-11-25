package uz.kidstoon.domain.repository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import uz.kidstoon.domain.entity.TakedownRequest;

import java.util.List;
import java.util.UUID;

@Repository
public interface TakedownRequestRepository extends JpaRepository<TakedownRequest, UUID> {

    List<TakedownRequest> findByStatus(String status);

    Page<TakedownRequest> findByStatus(String status, Pageable pageable);

    List<TakedownRequest> findByTenantId(UUID tenantId);

    List<TakedownRequest> findByYoutubeVideoId(String youtubeVideoId);
}
